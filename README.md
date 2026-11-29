# Invoice Processing

Group project for Large Scale IT and Cloud Computing (KEN3239/BCS3239).

Suppliers submit invoices through a REST API. The service checks every invoice against the
purchase order and the delivery record (three-way match), approves and pays correct invoices up to
an approval limit by itself, and sends only the exceptions to people: mismatches to the AP Clerk,
large amounts to the Finance Manager. Login is GitLab (OpenID Connect); roles are GitLab groups.

| Part | Where |
|---|---|
| Business rules (no framework code) | `src/main/java/lsit/invoices/core` |
| Use cases, one transaction each | `src/main/java/lsit/invoices/application` |
| PostgreSQL, GitLab login, S3 archive | `src/main/java/lsit/invoices/infrastructure` |
| REST API, error format, web pages | `src/main/java/lsit/invoices/api` |
| Database schema (Flyway) | `src/main/resources/db/migration` |
| Container | `Dockerfile`, `docker-compose.yml` |
| Azure infrastructure (OpenTofu) | `infra/` |
| Pipeline | `.gitlab-ci.yml` |

## Run it locally

Requirements: Java 21, Maven, PostgreSQL 16 (or Docker).

**Database.** With Docker: `docker compose up -d db`. Without Docker (macOS):

```bash
brew install postgresql@16 && brew services start postgresql@16
psql postgres -c "CREATE USER invoices WITH PASSWORD 'invoices' CREATEDB;"
createdb -O invoices invoices
createdb -O invoices invoices_test
```

**GitLab login.** Create the OAuth application once (see below), then:

```bash
export GITLAB_CLIENT_ID=...  GITLAB_CLIENT_SECRET=...
export GITLAB_ROLE_GROUP_PREFIX=<full path of your group>
export DEMO_DATA=true
mvn spring-boot:run
```

Open http://localhost:8080 (web pages) or http://localhost:8080/swagger-ui/index.html (API).
After the first login, `GET /me` shows your GitLab user id (`gitlabUserId`). Put it in
`DEMO_SUPPLIER_A_GITLAB_ID` before the first start, or link it later as AP Clerk with
`PUT /suppliers/{id}/gitlab-user`.

The whole system with Docker: `cp .env.example .env`, fill it in, `docker compose up --build`.
This also starts MinIO, and finished invoices are archived there (console: http://localhost:9001).

## Tests

```bash
mvn test     # unit tests of the business rules, no database needed
mvn verify   # + integration tests T01-T12 against PostgreSQL (database invoices_test)
```

## GitLab setup (once)

1. Under `largescaleit-2026/projects` create the subgroup `group15` and invite the team members as **Owner**.
   Create the project `invoice-processing` inside it.
2. Create three subgroups: `role-supplier`, `role-apclerk`, `role-financemanager`.
   Add each person **explicitly as Owner** of the subgroup(s) for the role(s) they test.
   (The service reads the claim `https://gitlab.org/claims/groups/owner` by default; it only
   lists groups where the user is Owner. Set `GITLAB_GROUP_CLAIMS=groups` to use plain membership.)
3. In the group: *Settings > Applications*, add an application with scopes `openid profile email`
   and the redirect URIs
   `http://localhost:8080/login/oauth2/code/gitlab` and (after the first deploy)
   `https://<azure address>/login/oauth2/code/gitlab`.
4. *Settings > CI/CD > Variables*: `ARM_CLIENT_ID`, `ARM_TENANT_ID`, `ARM_SUBSCRIPTION_ID`
   (from the Azure bootstrap below), `GITLAB_CLIENT_ID`, `GITLAB_CLIENT_SECRET` (masked),
   `GITLAB_ROLE_GROUP_PREFIX`.
5. A runner: the university has no shared runner, so we run our own on a Mac
   (`brew install gitlab-runner colima docker`, `colima start`, register with the docker executor,
   `--docker-privileged` for the image build).

The image goes to an Azure Container Registry created by OpenTofu, not to the GitLab registry:
the GitLab registry (port 5050) is only reachable from inside the university network, so neither
our runner at home nor Azure could use it.

Azure (Azure for Students subscription), once, by the subscription Owner:

```bash
az login                                     # choose "Azure for Students"
az account set --subscription <subscription id>
for ns in Microsoft.App Microsoft.DBforPostgreSQL Microsoft.OperationalInsights \
          Microsoft.ContainerRegistry Microsoft.ManagedIdentity; do
  az provider register --namespace $ns
done
cd infra/bootstrap
tofu init
tofu apply -var subscription_id=<subscription id>
```

The bootstrap creates a managed identity that trusts GitLab's OIDC token for the `main` branch of
this project, gives it Contributor on the subscription and AcrPush on the registry, and creates the
container registry. Students may not register applications in Entra ID (`az ad sp create-for-rbac`
is refused), but a managed identity is an ordinary Azure resource, and it means the pipeline has
**no Azure password or client secret at all**. Put the outputs `ARM_CLIENT_ID`, `ARM_TENANT_ID`
and `ARM_SUBSCRIPTION_ID` into the CI/CD variables (they are identifiers, not secrets).

Regions: Azure for Students only allows `germanywestcentral`, `switzerlandnorth`, `norwayeast`,
`austriaeast` and `denmarkeast`. The smallest PostgreSQL size (B1ms) could only be created in
`denmarkeast` for our subscription, so the database runs there (`db_location`) and the app in
`switzerlandnorth` (`location`). Check first with
`az postgres flexible-server list-skus --location <region>` if you use another subscription.

## Try the live service

Live: https://ca-invoices-mbqpfc.whitepond-e1df5a2d.switzerlandnorth.azurecontainerapps.io

1. Log in with GitLab. `/me` shows your roles and your GitLab user id.
2. As AP Clerk, link your id to demo supplier A in Swagger (*API* link at the top):
   `PUT /suppliers/00000000-0000-0000-0000-000000000001/gitlab-user` with `{ "gitlabUserId": "<id>" }`.
3. As that supplier, submit invoices against the demo orders:

| Invoice | Order | Quantity × price | What happens |
|---|---|---|---|
| any number | PO-1001 | 500 × 10.00 | matched, approved and paid by the system (5,000 = limit) |
| any number | PO-1002 | 200 × 45.00 | MISMATCH (order price 40). AP Clerk can accept up to 8,000, not more |
| any number | PO-1004 | 100 × 80.00 | MATCHED, 8,000 > limit: Finance Manager approves, then confirms payment |
| same number again | PO-1001 | 500 × 10.00 | REJECTED as duplicate |
| any number | PO-1003 | 500 × 10.00 | MISMATCH (only 480 delivered) |

Each order can be invoiced once (rule R1), so on the live system PO-1001 and PO-1002 are already used
by our own test run. Locally, `docker compose down -v` gives a fresh database with all demo orders.

Remove everything after grading: `az group delete --name <resource group from tofu output>` and `tofu destroy` in `infra/bootstrap`.

## Pipeline

| Stage | Job | When |
|---|---|---|
| build | `mvn compile` | every push and merge request |
| test | `mvn verify` with a PostgreSQL service; `tofu fmt` + `tofu validate` | every push and merge request |
| package | multi-stage Docker build for linux/amd64, image tagged with the commit id, pushed to the Azure registry | default branch |
| deploy | `tofu plan` + `tofu apply`, state stored in GitLab | default branch, Azure configured |
| verify | health check, deployed version = commit, API answers 401 without login | default branch, Azure configured |

A second run with the same commit changes nothing on Azure (`tofu plan` shows no changes).

## API

| Method | Path | Role |
|---|---|---|
| POST | `/invoices` | Supplier |
| GET | `/invoices?status=&page=&size=` | all (suppliers: own only) |
| GET | `/invoices/{id}` | all (suppliers: own only, else 404) |
| POST | `/invoices/{id}/review` | AP Clerk |
| POST | `/invoices/{id}/approve` | Finance Manager |
| POST | `/invoices/{id}/reject` | Finance Manager |
| POST | `/invoices/{id}/payment/confirm` | Finance Manager |
| POST, GET | `/purchase-orders`, `/purchase-orders/{id}` | AP Clerk (create), all (read) |
| POST | `/purchase-orders/{id}/deliveries` | AP Clerk |
| POST, GET, PUT | `/suppliers`, `/suppliers/{id}/gitlab-user` | AP Clerk |
| GET | `/me` | logged in |

Errors: `{status, code, message, timestamp}` with 400, 401, 403, 404 or 409.
