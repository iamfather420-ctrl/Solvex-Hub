# Solvex-Hub ← Full-Build product delivery

Solvex-Hub consumes Full-Build enterprise APIs. It does not host a parallel marketplace.

| Concern | Owner |
|---------|--------|
| 21-stage pipeline + receipts | Full-Build |
| Marketplace publication | Full-Build |
| `record_verified_software_purchase` | Full-Build |
| Published catalog | `GET /api/enterprise/marketplace/catalog` |
| Artifact integrity | APK validates `artifactSha256` via `FullBuildEnterpriseClient.acceptArtifactBytes` |
| Payments | **Disabled** in Full-Build; Hub must not add a processor |

Configure `FullBuildEnterpriseClient.baseUrl` to the live Full-Build HTTPS origin before catalog use.

Legacy `SolveXService` / manus.computer job-board client is unrelated to enterprise product delivery.
