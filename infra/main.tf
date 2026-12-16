locals {
  name_prefix = "${var.project_name}-${var.environment}"
  tags = {
    Project     = var.project_name
    Environment = var.environment
    ManagedBy   = "terraform"
  }
}

# -----------------------------------------------------------------------------
# S3 Document Storage & Event Trigger
# -----------------------------------------------------------------------------
resource "aws_s3_bucket" "documents" {
  bucket        = var.s3_bucket_name
  force_destroy = var.environment != "prod"
  tags          = local.tags
}

resource "aws_s3_bucket_public_access_block" "documents" {
  bucket                  = aws_s3_bucket.documents.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_s3_bucket_cors_configuration" "documents" {
  bucket = aws_s3_bucket.documents.id

  cors_rule {
    allowed_headers = ["*"]
    allowed_methods = ["GET", "PUT", "POST", "HEAD"]
    allowed_origins = var.cors_allowed_origins
    max_age_seconds = 3600
  }
}

# -----------------------------------------------------------------------------
# RDS PostgreSQL Metadata Store (with ai_summary column)
# -----------------------------------------------------------------------------
resource "aws_security_group" "rds" {
  name        = "${local.name_prefix}-rds-sg"
  description = "Allow PostgreSQL access for Bedrock Document Vault services"
  vpc_id      = var.vpc_id
  tags        = local.tags

  ingress {
    from_port   = 5432
    to_port     = 5432
    protocol    = "tcp"
    cidr_blocks = ["10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16"]
  }

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }
}

resource "aws_db_subnet_group" "rds" {
  count      = length(var.subnet_ids) >= 2 ? 1 : 0
  name       = "${local.name_prefix}-db-subnets"
  subnet_ids = var.subnet_ids
  tags       = local.tags
}

resource "aws_db_instance" "vault" {
  identifier             = "${local.name_prefix}-postgres"
  engine                 = "postgres"
  engine_version         = "16.4"
  instance_class         = var.db_instance_class
  allocated_storage      = 20
  storage_encrypted      = true
  db_name                = var.db_name
  username               = var.db_username
  password               = var.db_password
  vpc_security_group_ids = [aws_security_group.rds.id]
  db_subnet_group_name   = length(aws_db_subnet_group.rds) > 0 ? aws_db_subnet_group.rds[0].name : null
  skip_final_snapshot    = var.environment != "prod"
  publicly_accessible    = false
  tags                   = local.tags
}

# -----------------------------------------------------------------------------
# IAM Role & Policy for Lambda (Bedrock InvokeModel + S3 Read + CloudWatch Logs)
# -----------------------------------------------------------------------------
data "aws_iam_policy_document" "lambda_assume_role" {
  statement {
    effect  = "Allow"
    actions = ["sts:AssumeRole"]

    principals {
      type        = "Service"
      identifiers = ["lambda.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "summarizer_lambda" {
  name               = "${local.name_prefix}-summarizer-role"
  assume_role_policy = data.aws_iam_policy_document.lambda_assume_role.json
  tags               = local.tags
}

data "aws_iam_policy_document" "summarizer_permissions" {
  statement {
    sid       = "AllowBedrockInvokeModel"
    effect    = "Allow"
    actions   = ["bedrock:InvokeModel"]
    resources = ["arn:aws:bedrock:${var.aws_region}::foundation-model/${var.bedrock_model_id}"]
  }

  statement {
    sid       = "AllowS3DocumentRead"
    effect    = "Allow"
    actions   = ["s3:GetObject"]
    resources = ["${aws_s3_bucket.documents.arn}/*"]
  }

  statement {
    sid    = "AllowCloudWatchLogs"
    effect = "Allow"
    actions = [
      "logs:CreateLogGroup",
      "logs:CreateLogStream",
      "logs:PutLogEvents",
    ]
    resources = ["arn:aws:logs:${var.aws_region}:*:*"]
  }
}

resource "aws_iam_policy" "summarizer_permissions" {
  name        = "${local.name_prefix}-summarizer-policy"
  description = "Grants Bedrock InvokeModel, S3 read, and CloudWatch logging permissions to the summarizer Lambda."
  policy      = data.aws_iam_policy_document.summarizer_permissions.json
  tags        = local.tags
}

resource "aws_iam_role_policy_attachment" "summarizer_permissions" {
  role       = aws_iam_role.summarizer_lambda.name
  policy_arn = aws_iam_policy.summarizer_permissions.arn
}

# -----------------------------------------------------------------------------
# Java 21 AWS Lambda Summarizer & S3 Bucket Notification
# -----------------------------------------------------------------------------
resource "aws_lambda_function" "summarizer" {
  function_name = "${local.name_prefix}-summarizer"
  description   = "Reads newly uploaded documents from S3, invokes AWS Bedrock for a 2-sentence summary, and updates RDS."
  role          = aws_iam_role.summarizer_lambda.arn
  handler       = "com.vault.lambda.DocumentSummarizerHandler::handleRequest"
  runtime       = "java21"
  memory_size   = 1024
  timeout       = 60
  filename      = var.lambda_jar_path
  # Guard hash calculation so terraform validate succeeds before JAR packaging in CI
  source_code_hash = fileexists(var.lambda_jar_path) ? filebase64sha256(var.lambda_jar_path) : null

  environment {
    variables = {
      BEDROCK_MODEL_ID          = var.bedrock_model_id
      DB_JDBC_URL               = "jdbc:postgresql://${aws_db_instance.vault.endpoint}/${var.db_name}"
      DB_USER                   = var.db_username
      DB_PASSWORD               = var.db_password
      AWS_ENDPOINT_URL          = var.use_localstack ? var.localstack_endpoint : ""
      BEDROCK_ENDPOINT_OVERRIDE = var.use_localstack ? var.localstack_endpoint : ""
    }
  }

  tags = local.tags
}

resource "aws_lambda_permission" "allow_s3_invoke" {
  statement_id  = "AllowExecutionFromS3Bucket"
  action        = "lambda:InvokeFunction"
  function_name = aws_lambda_function.summarizer.function_name
  principal     = "s3.amazonaws.com"
  source_arn    = aws_s3_bucket.documents.arn
}

resource "aws_s3_bucket_notification" "document_uploaded" {
  bucket = aws_s3_bucket.documents.id

  lambda_function {
    lambda_function_arn = aws_lambda_function.summarizer.arn
    events              = ["s3:ObjectCreated:*"]
    filter_prefix       = "documents/"
  }

  depends_on = [aws_lambda_permission.allow_s3_invoke]
}
