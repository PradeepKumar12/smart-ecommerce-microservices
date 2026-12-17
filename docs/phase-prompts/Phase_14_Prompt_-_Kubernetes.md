# PHASE-14: KUBERNETES (LOCAL, FREE)

Use kind or minikube only. Check kubectl and kind/minikube versions. If missing, report and mark steps UNVERIFIED. Do not install software that needs elevated access without asking.

Create in deploy/k8s/ (plain manifests or Kustomize; Helm only if installed):

- Namespace, Deployment and Service per service
- MySQL and Kafka as StatefulSets (local dev only, document the limitations)
- ConfigMap for settings, Secret for credentials (values come from the user's local env, never committed)
- Readiness and liveness probes (Actuator), resource requests and limits
- Ingress or port-forward for the gateway and frontend
- HorizontalPodAutoscaler for one service as a demo
- Rolling update settings

Document: cluster create, load images into kind, apply, verify, delete. Test it for real if the tools exist and report results.

Use only free tools. Update README.md and docs/. Run `mvn clean verify` (and `npm run build` if frontend changed) and report real results.

Stop after Kubernetes.
