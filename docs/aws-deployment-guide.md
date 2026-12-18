# AWS Deployment Guide (Documentation Only)

> **NOT APPLIED:** this guide and the Terraform examples do not provision
> infrastructure. Do not use a real AWS account for this phase. Do not run
> `terraform apply` or AWS CLI commands against an account. Every AWS resource
> below may incur charges; verify current regional pricing, eligibility and
> free-tier limits yourself before any future use.

## Suggested mapping

| Concern | AWS mapping | How it fits this application | Cost note |
|---|---|---|---|
| Container registry | Amazon ECR | Store the seven Java service images and frontend image. The current CD workflow publishes to GHCR only; ECR publishing is not configured. | Storage, scanning and data transfer can cost money. Verify [ECR pricing](https://aws.amazon.com/ecr/pricing/) and free-tier terms. |
| Container hosting | Amazon ECS with AWS Fargate | Run the gateway, backend services and frontend as separate tasks/services. Put tasks in private subnets where practical and grant only required task-role permissions. | Fargate vCPU/memory runtime, storage, networking and public IPv4 usage may cost money. Verify [Fargate pricing](https://aws.amazon.com/fargate/pricing/). |
| Relational database | Amazon RDS for MySQL | Keep data isolated by service; use separate databases/users and do not create cross-service joins. Configure backups, encryption, private access and maintenance windows. | DB instances, storage, backups, I/O and data transfer can cost money. Verify [RDS for MySQL pricing](https://aws.amazon.com/rds/mysql/pricing/). |
| Messaging | Amazon MSK | Host Kafka topics for versioned domain events, outbox publishing and saga consumers. Configure replication, retention, access control and monitoring to match the event contracts. | Brokers, storage, data transfer and optional monitoring can cost money. Verify [MSK pricing](https://aws.amazon.com/msk/pricing/). |
| Public HTTP entry | Application Load Balancer | Route `/api/*` to the gateway target group and other paths to the frontend. Terminate TLS and keep service/database listeners private. | ALB hours, capacity units, public IPv4 and data transfer can cost money. Verify [load balancer pricing](https://aws.amazon.com/elasticloadbalancing/pricing/). |
| Credentials | AWS Secrets Manager | Store database passwords and the JWT signing secret; grant access using the ECS task role and inject only the needed values. Never inline secret values in task definitions, images, GitHub variables or Terraform state. | Secret storage and API calls can cost money. Verify [Secrets Manager pricing](https://aws.amazon.com/secrets-manager/pricing/). |
| Logs and metrics | Amazon CloudWatch | Send structured service logs, set retention, create alarms for errors, consumer lag, saturation and database health. Avoid logging tokens or passwords. | Log ingestion, storage, queries, metrics and alarms can cost money. Verify [CloudWatch pricing](https://aws.amazon.com/cloudwatch/pricing/). |
| Network | Amazon VPC and related networking | Use private subnets/security groups for tasks, RDS and MSK; expose only the load balancer. Prefer VPC endpoints where justified and review egress paths. | NAT gateways, endpoints, public IPv4 and data transfer can cost money even when services appear idle. Verify current [VPC pricing](https://aws.amazon.com/vpc/pricing/). |
| Cost alerts | AWS Budgets | Set a monthly budget and email alerts before creating resources; use actual and forecasted spend thresholds. | Budget features and related notifications may have charges or plan limits. Verify [AWS Budgets pricing](https://aws.amazon.com/aws-cost-management/aws-budgets/pricing/). |

This is a target architecture, not a deployable production design. The
illustrative Terraform in [deploy/aws/terraform](../deploy/aws/terraform/)
creates only ECR repositories, an ECS cluster, log-group metadata and a
Secrets Manager secret metadata resource. It intentionally does not create
ECS tasks, a VPC, an ALB, RDS, MSK, secret values, or any running application.
Those omitted components require a separate security, availability and cost
review.

For production, also define service-specific IAM task roles, network boundaries,
health checks, autoscaling, encrypted backups, alert ownership, retention and
incident recovery. Keep service database access isolated. Use short-lived
GitHub OIDC credentials if a future workflow needs AWS access; this repository
does not configure an AWS role or cloud deployment.

## CI/CD boundary

`.github/workflows/ci.yml` runs Maven backend verification and frontend lint,
tests and build. The required status-check job remains named `ci-success`.
`.github/workflows/cd.yml` runs only after a push to `master`; it calls CI,
waits for the configured `production` environment approval, then builds and
pushes images to `ghcr.io`. It does **not** deploy to AWS, use AWS credentials,
or create any cloud resource.

## Free-tier and usage limits

GitHub quotas change. The published GitHub Free plan currently includes:

- Standard GitHub-hosted runner usage for public repositories at no charge.
- For private repositories, USD $12 of included GitHub Actions compute usage
  per month, rather than a fixed minute allowance.
- 500 MB storage shared between GitHub Actions artifacts and GitHub Packages
  for non-container packages, plus 1 GB monthly data transfer for those packages.
  GitHub currently states that Container registry
  image storage and bandwidth are free; verify that policy before relying on it.

Additional usage may be billed. Check current [GitHub included usage](https://docs.github.com/billing/reference/product-usage-included),
[GitHub Actions billing](https://docs.github.com/en/billing/concepts/product-billing/github-actions)
and [GitHub Packages billing](https://docs.github.com/en/billing/concepts/product-billing/github-packages)
before enabling the workflow or retaining artifacts.

No object storage is currently needed by the application. If a local
object-storage feature is added, use the free, self-hosted MinIO option for
development; this phase does not provision AWS object storage.

## Cost safety

1. Before any future AWS work, use a dedicated sandbox account, verify the
   selected region and services, and create an AWS Budget with low actual and
   forecasted-spend alerts sent to an address you monitor. Alerts are not a
   hard spending cap; review usage and stop resources yourself.
2. Tag resources with an owner, project and expiry date. Avoid always-on MSK,
   RDS, NAT gateways and load balancers for short experiments; stop or delete
   temporary resources promptly.
3. Clean up in dependency order: drain and delete ECS services/tasks; remove
   ALB listeners, target groups and the ALB; delete the empty ECS cluster; then remove MSK and
   RDS resources after deciding whether backups/snapshots must be retained;
   remove ECR images/repositories, CloudWatch log groups and Secrets Manager
   secrets; finally remove VPC networking resources. Check for NAT gateways,
   public IPv4 addresses, snapshots, retained logs and secret recovery windows
   that can continue to incur charges.
4. Never commit AWS keys, GitHub tokens, `.env`, secret values, `*.tfvars` or
   Terraform state. Use role-based short-lived credentials for any future
   authorized AWS work. Do not use the example Terraform without reviewing
   every resource and its estimated cost.

## Terraform validation

The files in `deploy/aws/terraform/` are marked **NOT APPLIED**. They contain
no account identifiers or secret values. If Terraform is installed, formatting
and configuration validation can be performed without applying resources:

```powershell
terraform -chdir=deploy/aws/terraform fmt -check
terraform -chdir=deploy/aws/terraform init -backend=false
terraform -chdir=deploy/aws/terraform validate
```

`terraform init` downloads the declared provider plugin but does not contact an
AWS account or provision resources. Do not run `terraform plan` or `terraform
apply` as part of this phase.
