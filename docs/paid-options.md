# Paid Options

| Option | Why normally used | Free equivalent used | Verify pricing yourself |
|---|---|---|---|
| Docker Desktop | Desktop container runtime and management UI | Docker Engine in WSL2 or Podman; review organizational licensing before choosing Docker Desktop | Pricing and licensing may change; verify current terms yourself |
| Managed Kafka | Hosted Kafka operations | Apache Kafka in Docker KRaft mode | Pricing and licensing may change |
| Managed MySQL | Hosted database operations | MySQL Community in Docker | Pricing and licensing may change |
| Managed Kubernetes | Hosted cluster operations | kind or minikube | Pricing and licensing may change |
| Managed Redis-compatible store | Shared rate-limiting and cache state | Valkey, an open-source Redis-compatible store, in local Compose/Kubernetes | Managed-service pricing and terms may change; verify them before selection |
| Hosted payment processor | Accepting and processing customer payments | Deterministic local payment simulator; no external payment calls | Verify pricing yourself before any future provider selection |
| Hosted email delivery provider | Sending transactional emails | Store simulated notification records locally; no emails are sent | Verify pricing yourself before any future provider selection |
| Amazon ECR | Store and scan container images | Local Docker images; current CD publishes to GHCR | Storage, scanning and transfer may cost money; verify [ECR pricing](https://aws.amazon.com/ecr/pricing/) |
| Amazon ECS with Fargate | Run container tasks without managing hosts | kind or minikube locally | Compute, storage, network and public IPv4 may cost money; verify [Fargate pricing](https://aws.amazon.com/fargate/pricing/) |
| Amazon RDS for MySQL | Managed relational database | MySQL Community locally | Instances, storage, backups and I/O may cost money; verify [RDS pricing](https://aws.amazon.com/rds/mysql/pricing/) |
| Amazon MSK | Managed Kafka operations | Apache Kafka in KRaft mode locally | Broker-hours, storage and transfer may cost money; verify [MSK pricing](https://aws.amazon.com/msk/pricing/) |
| Application Load Balancer | Public HTTP routing and TLS entry | Local gateway port-forward / Compose Nginx proxy | Hours, capacity units, IPv4 and transfer may cost money; verify [load balancer pricing](https://aws.amazon.com/elasticloadbalancing/pricing/) |
| AWS Secrets Manager | Managed application secrets | Local ignored `.env` and Kubernetes Secret examples | Secret storage and API calls may cost money; verify [Secrets Manager pricing](https://aws.amazon.com/secrets-manager/pricing/) |
| Amazon CloudWatch | Central logs, metrics and alarms | Local container/Kubernetes logs | Ingestion, storage, queries and alarms may cost money; verify [CloudWatch pricing](https://aws.amazon.com/cloudwatch/pricing/) |
| Amazon VPC networking | Private network isolation | Local Docker bridge / Kubernetes network | NAT gateways, endpoints, public IPv4 and transfer may cost money; verify [VPC pricing](https://aws.amazon.com/vpc/pricing/) |
| AWS Budgets | Billing alerts and spending visibility | Local cost estimates and manual cleanup checklist | Verify current [AWS Budgets pricing and limits](https://aws.amazon.com/aws-cost-management/aws-budgets/pricing/) |
| GitHub Actions / non-container GitHub Packages over included usage | CI runners, artifacts and private package storage | Use public-repository standard runners where eligible; remove stale artifacts | Allowances are plan-dependent and shared; GHCR container image storage/bandwidth are currently free, but verify [GitHub usage allowances](https://docs.github.com/billing/reference/product-usage-included) and [package billing](https://docs.github.com/en/billing/concepts/product-billing/github-packages) |
| Object storage for a future local upload feature | Persist user-uploaded objects | MinIO, self-hosted under the free open-source license | No object storage is currently required by the app; review future storage and operations needs before selecting a hosted option |
