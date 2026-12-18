# NOT APPLIED. Documentation example; never run terraform apply.
output "ecr_repository_urls" {
  description = "Example ECR repository URLs. This example does not push images."
  value       = { for name, repository in aws_ecr_repository.application : name => repository.repository_url }
}

output "ecs_cluster_name" {
  description = "Example ECS cluster name. No ECS services or tasks are created."
  value       = aws_ecs_cluster.application.name
}

output "secret_arn" {
  description = "Metadata-only Secrets Manager secret; no secret version or value is created."
  value       = aws_secretsmanager_secret.application.arn
}
