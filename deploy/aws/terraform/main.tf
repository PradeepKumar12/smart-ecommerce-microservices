# NOT APPLIED. These examples can create billable AWS resources if applied.
locals {
  application_services = toset([
    "api-gateway",
    "auth-user-service",
    "product-service",
    "inventory-service",
    "order-service",
    "payment-service",
    "notification-service",
    "frontend",
  ])
}

resource "aws_ecr_repository" "application" {
  for_each = local.application_services

  name                 = "${var.name_prefix}/${each.key}"
  image_tag_mutability = "MUTABLE"
  force_delete         = false

  image_scanning_configuration {
    scan_on_push = true
  }

  encryption_configuration {
    encryption_type = "AES256"
  }

  tags = merge(var.tags, {
    Name = "${var.name_prefix}-${each.key}"
  })
}

resource "aws_ecs_cluster" "application" {
  name = "${var.name_prefix}-cluster"

  tags = merge(var.tags, {
    Name = "${var.name_prefix}-cluster"
  })
}

resource "aws_cloudwatch_log_group" "application" {
  for_each = local.application_services

  name              = "/ecs/${var.name_prefix}/${each.key}"
  retention_in_days = 7

  tags = merge(var.tags, {
    Name = "${var.name_prefix}-${each.key}-logs"
  })
}

resource "aws_secretsmanager_secret" "application" {
  name                    = "${var.name_prefix}/application"
  recovery_window_in_days = 7

  tags = merge(var.tags, {
    Name = "${var.name_prefix}-application-secrets"
  })
}
