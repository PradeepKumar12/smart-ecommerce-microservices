# PHASE-15: AWS-READY DOCUMENTATION AND CI/CD (FREE ONLY)

Do NOT use a real AWS account. Do NOT run `terraform apply`, `aws` CLI against a real account, or create any cloud resource.

Create:

- docs/aws-deployment-guide.md: how this system would map to AWS (ECR, container hosting, managed MySQL, managed Kafka, load balancer, secrets, logging). For each AWS service, add a short note that it may cost money and that the user must verify pricing and free-tier limits themselves
- deploy/aws/terraform/ : example Terraform files for the guide. Validate only with `terraform fmt` and `terraform validate` (no credentials needed). Mark them NOT APPLIED
- Update docs/paid-options.md for every paid AWS service mentioned
- Use MinIO (free) if object storage is needed locally
- Review and complete the existing .github/workflows/ci.yml (backend build and test; frontend lint, test, build). Keep the job name ci-success, it is a required check. State free-tier limits in the docs
- Review and complete .github/workflows/cd.yml: on master only, after CI and the production environment approval, build Docker images and push to ghcr.io. No cloud deployment
- Keep the branch rules in docs/git-workflow.md in step with the workflows

Add a "Cost safety" section: billing alerts, cleanup order, never commit credentials.

Use only free tools. Update README.md and docs/. Run `mvn clean verify` (and `npm run build` if frontend changed) and report real results.

Stop after AWS docs and CI/CD.
