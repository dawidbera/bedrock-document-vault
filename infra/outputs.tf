output "s3_bucket_name" {
  description = "Provisioned S3 bucket storing uploaded documents."
  value       = aws_s3_bucket.documents.bucket
}

output "lambda_function_name" {
  description = "Java Lambda function triggered by S3 ObjectCreated events."
  value       = aws_lambda_function.summarizer.function_name
}

output "lambda_function_arn" {
  description = "ARN of the document summarizer Lambda function."
  value       = aws_lambda_function.summarizer.arn
}

output "iam_policy_arn" {
  description = "IAM policy granting bedrock:InvokeModel and S3 read access."
  value       = aws_iam_policy.summarizer_permissions.arn
}

output "rds_endpoint" {
  description = "PostgreSQL RDS endpoint storing document metadata and AI summaries."
  value       = aws_db_instance.vault.endpoint
}
