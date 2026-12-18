# Local Kubernetes Deployment

This is a local learning/demo deployment for kind or minikube, not a
production-ready topology. MySQL and Kafka each run as a single-replica
StatefulSet with local persistent volume claims. They have no high availability,
automated backup, managed storage, or disaster recovery. All service containers
use the MySQL root account for this isolated demo. Do not reuse these settings
for a shared or production cluster.

The gateway's login limiter uses the single-replica Valkey deployment in this
namespace. It is intentionally ephemeral and has no authentication in this
isolated demo; production must use a secured, shared Redis-compatible store
with TLS, an externally managed password and an availability strategy suitable
for the deployment.

The generated ConfigMap activates the `dev` Spring profile so service-local
OpenAPI/Swagger documentation is available inside the cluster. These manifests
are intentionally not a production profile; production deployments must use
`prod`, externalize required settings and apply suitable ingress, network,
database-account, backup and secret-management controls.

## Prerequisites

- Docker Engine or another supported local container runtime
- `kubectl`
- `kind` or `minikube`
- PowerShell 5.1+ for the supplied image build/load script
- At least 6 CPU cores and 8 GiB memory available to the local cluster

Check tool versions before creating a cluster:

```powershell
kubectl version --client
kind version
minikube version
```

Only the selected cluster tool needs to be installed. No tool was installed
during this implementation.

## Create a local cluster

For kind:

```powershell
kind create cluster --name smart-ecommerce --config deploy/k8s/kind-cluster.yaml
kubectl cluster-info --context kind-smart-ecommerce
```

For minikube:

```powershell
minikube start --cpus=6 --memory=8192
kubectl config use-context minikube
```

The product-service HPA needs Metrics Server. For minikube, enable its local
addon with `minikube addons enable metrics-server`. For kind, install a
Metrics Server version compatible with the cluster using the project's
official installation instructions before expecting HPA metrics.

## Configure local credentials

The Kustomize secret generator reads `deploy/k8s/secrets.env`, which is ignored
by Git. Create it from the example and replace both placeholders with the
values in your local `.env`:

```powershell
Copy-Item deploy/k8s/secrets.env.example deploy/k8s/secrets.env
notepad deploy/k8s/secrets.env
```

`MYSQL_ROOT_PASSWORD` and `JWT_SECRET` must match the values used to build the
local stack; JWT must be at least 32 bytes. `ADMIN_PASSWORD` is optional and
should be left blank unless configuring a local admin account. Never commit
`secrets.env` or paste real credentials into manifests. Kubernetes Secret
values are not encrypted by default in a local cluster; this is not a
production secrets-management solution.

## Build and load local images

The script builds seven Java images and the frontend from the Phase 13
Dockerfiles, then loads them into the selected cluster. Run from the repository
root:

```powershell
.\deploy\k8s\load-images.ps1 -Cluster kind
```

For minikube, use `-Cluster minikube`. The image names are
`smart-ecommerce/<service>:local`; the manifests use `IfNotPresent`, so the
cluster uses the locally loaded images.

## Apply and verify

```powershell
kubectl apply -k deploy/k8s
kubectl rollout status statefulset/mysql -n ecommerce --timeout=10m
kubectl rollout status statefulset/kafka -n ecommerce --timeout=10m
kubectl wait --for=condition=available deployment --all -n ecommerce --timeout=10m
kubectl get deployments,statefulsets,services,hpa,pvc -n ecommerce
kubectl get pods -n ecommerce -w
```

Forward the gateway and frontend in separate terminals:

```powershell
kubectl port-forward -n ecommerce service/api-gateway 8080:8080
kubectl port-forward -n ecommerce service/frontend 3000:8080
```

Open `http://localhost:3000`. Check gateway health at
`http://localhost:8080/actuator/health`. To exercise the registration, login
and product-listing journey, use `node scripts/smoke-compose.mjs` while both
forwards are running.

The HPA object targets product-service CPU at 70% of its request, with one to
three replicas. HPA scaling remains inactive until Metrics Server provides
resource metrics; check it with `kubectl get hpa -n ecommerce` and
`kubectl top pods -n ecommerce`.

## Troubleshooting

- `ImagePullBackOff`: confirm the image build/load script used the same cluster
  name/context as `kubectl`, and that all eight image tags exist locally.
- Pods stuck in `Init`: inspect `kubectl describe pod` and confirm MySQL/Kafka
  StatefulSets are ready.
- MySQL fails on first startup: check the Secret keys and MySQL logs. The
  database creation script runs only when the data directory is empty.
- Gateway returns 503 for login: confirm the Valkey deployment is available
  with `kubectl get pods -n ecommerce -l app=valkey` and inspect its logs.
- `Pending` PVCs: check the local cluster's default StorageClass and available
  disk.
- HPA shows `<unknown>`: install/enable Metrics Server and wait for its first
  metrics scrape.
- Gateway returns 503: inspect the gateway and backend pod logs and check that
  backend readiness probes pass.

View logs with `kubectl logs -n ecommerce deployment/<name>` or
`kubectl logs -n ecommerce statefulset/<name>`.

## Delete the deployment

Delete the Kustomize resources:

```powershell
kubectl delete -k deploy/k8s
```

StatefulSet PVCs may remain after deleting workloads. Inspect them before
cleanup:

```powershell
kubectl get pvc -n ecommerce
```

Deleting these claims permanently deletes the local MySQL and Kafka data:

```powershell
kubectl delete pvc --all -n ecommerce
```

Delete a kind cluster only when you want to remove the entire local cluster:

```powershell
kind delete cluster --name smart-ecommerce
```

For minikube, use `minikube delete`.

## Verification status

`kubectl`, kind and minikube were unavailable in the implementation
environment. Manifest validation, image loading, cluster startup and
application smoke testing are **UNVERIFIED** here. Follow the steps above on a
machine with the required local tools to complete the runtime check.
