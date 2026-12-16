variable "aws_region" {
  description = "AWS region for S3, Lambda, RDS, and Bedrock resources."
  type        = string
  default     = "us-east-1"
}

variable "project_name" {
  description = "Resource naming prefix."
  type        = string
  default     = "bedrock-document-vault"
}

variable "environment" {
  description = "Deployment environment label (dev, staging, prod)."
  type        = string
  default     = "dev"
}

variable "s3_bucket_name" {
  description = "Globally unique S3 bucket name for uploaded documents."
  type        = string
}

variable "bedrock_model_id" {
  description = "AWS Bedrock Foundation Model identifier used by the Lambda summarizer."
  type        = string
  default     = "anthropic.claude-3-haiku-20240307-v1:0"
}

variable "lambda_jar_path" {
  description = "Path to the shaded Java Lambda artifact."
  type        = string
  default     = "../lambda/target/document-summarizer-lambda.jar"
}

variable "db_name" {
  description = "PostgreSQL database name."
  type        = string
  default     = "document_vault"
}

variable "db_username" {
  description = "PostgreSQL master username."
  type        = string
  default     = "vault_user"
}

variable "db_password" {
  description = "PostgreSQL master password."
  type        = string
  sensitive   = true
}

variable "db_instance_class" {
  description = "RDS PostgreSQL instance class."
  type        = string
  default     = "db.t4g.micro"
}

variable "vpc_id" {
  description = "Optional VPC ID for RDS security group; falls back to default VPC when null."
  type        = string
  default     = null
}

variable "subnet_ids" {
  description = "Optional subnet IDs for the RDS DB subnet group."
  type        = list(string)
  default     = []
}

variable "cors_allowed_origins" {
  description = "Origins allowed to access S3 directly if needed by frontend clients."
  type        = list(string)
  default     = ["http://localhost:4200"]
}

variable "use_localstack" {
  description = "Enable LocalStack endpoint overrides and test credentials."
  type        = bool
  default     = false
}

variable "localstack_endpoint" {
  description = "LocalStack gateway URL."
  type        = string
  default     = "http://localhost:4566"
}
