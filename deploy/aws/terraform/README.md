# NOT APPLIED

These are illustrative Terraform examples only. They were not applied and do
not create AWS resources in this repository. Do not run `terraform apply`.

The examples cover ECR repositories, an ECS cluster, CloudWatch log groups and
Secrets Manager metadata. They intentionally omit a complete network, task
definitions, load balancer, RDS database and MSK cluster. Those components
require architecture, security and cost review before any future implementation.
The ECR example permits mutable tags to match the current `latest` tagging
convention; use immutable release tags if that convention is changed.

No AWS credentials, secret values, backend configuration or account IDs belong
in this directory. Terraform state, local provider data and `*.tfvars` are
ignored by Git.
