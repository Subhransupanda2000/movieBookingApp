# Kubernetes deployment

The Helm chart deploys all 14 Spring Boot services as stateless Deployments behind in-cluster Services. It does not install the databases, Kafka, Redis, Zipkin, Prometheus, Grafana, an ingress controller, or a metrics server. Run these as managed services or install and operate them separately; the application chart expects their endpoints to be available.

## Before installation

1. Build and push each service image to a registry available to the cluster. Use the same immutable tag for the chart's `global.imageTag`.
2. Create the `movie-booking-runtime` Secret in the target namespace. Store database URLs, usernames, and passwords for each stateful service, plus JWT and internal service secrets. Use an external secrets operator for production. Do not commit Secret manifests or `.env` files.
3. Provision Kafka, PostgreSQL databases, Redis, Zipkin, an ingress controller, and metrics-server. Set `global.kafkaBootstrapServers`, `global.redisHost`, `global.redisPort`, and `global.zipkinEndpoint` to reachable endpoints. Inventory treats Redis as an optional seat-map cache and falls back to PostgreSQL on cache failure; the gateway uses Redis token buckets for rate limiting and fails open on Redis errors. If Redis authentication is enabled, create the referenced Secret and set `global.redisPasswordSecretName`; do not put its password in values files.
4. Configure TLS at the ingress controller and set `ingress.tls` and the production hostname in an environment-specific values file.

Each service receives only the keys in its `secretEnv` list. Database keys use this pattern: `<SERVICE>_DB_URL`, `<SERVICE>_DB_USERNAME`, and `<SERVICE>_DB_PASSWORD` (for example, `BOOKING_DB_URL`). Additional required keys are `JWT_SECRET_BASE64`, `INVENTORY_INTERNAL_TOKEN`, `BOOKING_INTERNAL_TOKEN`, `MOVIE_ADMIN_TOKEN`, and `PAYMENT_WEBHOOK_SECRET`. The chart does not provide development fallback secrets.

Example local secret creation from a private, ignored env file:

```bash
kubectl create namespace movie-booking
kubectl -n movie-booking create secret generic movie-booking-runtime --from-env-file=.env.k8s
```

The `.env.k8s` file must contain all keys referenced by the enabled services. Keep it outside source control and restrict access. Production deployments should source these values from a managed secret store. Set `services.api-gateway.rateLimitTrustedProxyCount` in the Helm values to match the exact trusted proxy hops that append `X-Forwarded-For`; the chart default uses the direct socket peer and ignores forwarding headers.

## Build and install

Build the service images from the shared Dockerfile (run from the repository root; replace the registry and version with your own):

```bash
modules="api-gateway auth-service user-service movie-service theatre-service showtime-service inventory-service booking-service payment-service notification-service search-service recommendation-service review-service admin-service"
for module in $modules; do
  docker build -f platform/Dockerfile --build-arg SERVICE_MODULE="$module" \
    -t registry.example.com/movie-booking/"$module":0.1.0 platform
  docker push registry.example.com/movie-booking/"$module":0.1.0
done
```

Create an environment values file that overrides the image registry/tag, infrastructure endpoints, and ingress host. For a cluster with metrics-server and an ingress controller:

```bash
helm lint platform/kubernetes/helm/movie-booking
helm template movie-booking platform/kubernetes/helm/movie-booking \
  --namespace movie-booking -f platform/kubernetes/values-prod.yaml
helm upgrade --install movie-booking platform/kubernetes/helm/movie-booking \
  --namespace movie-booking --create-namespace \
  -f platform/kubernetes/values-prod.yaml
kubectl -n movie-booking get deployments,pods,services,hpa,pdb
```

`values-prod.yaml` is intentionally environment-specific and is not checked in. The chart defaults use the local image names from Docker Compose and a sample Kafka/Zipkin DNS location; they are not a production-ready endpoint or registry configuration.

## Rollout and operations

Each service uses a rolling update with `maxUnavailable: 0`, a startup probe for slow JVM startup, readiness/liveness probes on the management port, and a PodDisruptionBudget. The public Ingress routes to the API Gateway only. Management ports are container ports used for probes and Prometheus pod scraping; the Services expose only application HTTP ports. Startup and liveness use Spring's liveness group, so a database outage does not by itself restart an otherwise live JVM; readiness uses the full health endpoint so dependency failures remove the pod from service traffic.

For Prometheus running in Kubernetes, merge [`prometheus-scrape-job.yaml`](prometheus-scrape-job.yaml) into its `scrape_configs`. The Prometheus ServiceAccount needs `get`, `list`, and `watch` access to pods in the application namespace. Update the job namespace and the chart's `networkPolicy.monitoringNamespace` / `monitoringPodSelector` for your cluster. The existing [`../monitoring/prometheus.yml`](../monitoring/prometheus.yml) is for Docker Compose and uses static DNS targets.

An optional ingress NetworkPolicy can limit application ports to peer application pods and the ingress controller, and management ports to the Prometheus pods. Set `networkPolicy.enabled: true` only when the cluster CNI enforces NetworkPolicies; match the ingress controller namespace and Prometheus pod labels to your installation. The policy does not restrict egress to Kafka, databases, or tracing.

HPA resources target CPU and memory utilization and require metrics-server. Their initial min/max replica counts are starting values, not capacity claims; tune them from measured load and database/Kafka budgets. HPA changes pod counts but does not increase database connection capacity automatically. `global.databasePoolMax` and `global.databasePoolMin` set each application's Hikari pool bounds; ensure each service's pool maximum multiplied by its HPA maximum fits that service database's connection budget.

Useful commands:

```bash
kubectl -n movie-booking rollout status deployment/movie-booking-api-gateway
kubectl -n movie-booking describe pod <pod-name>
kubectl -n movie-booking logs deployment/movie-booking-booking-service --tail=200
kubectl -n movie-booking get hpa
helm -n movie-booking history movie-booking
helm -n movie-booking rollback movie-booking <revision>
```

Kubernetes starts workloads concurrently; unlike Compose `depends_on`, it does not serialize service startup. Applications must retry their external dependencies and report readiness only when able to serve. Database/Kafka failures, schema migrations, and message replay still require the recovery procedures defined for each service.
