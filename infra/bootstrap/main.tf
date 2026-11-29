# One-time bootstrap, applied by a team member from a laptop (az login as Owner of the subscription).
#
# It creates what the pipeline needs before it can deploy anything itself:
#   - a user-assigned managed identity that the pipeline logs in as,
#   - a federated credential: Azure trusts GitLab's OIDC token for the main branch of our project,
#     so the pipeline needs NO password or client secret at all,
#   - the Contributor role for that identity on the subscription,
#   - the container registry the pipeline pushes images to.
#
# The university does not allow students to register applications in Entra ID
# (az ad sp create-for-rbac fails), but a managed identity is an ordinary Azure resource.

terraform {
  required_version = ">= 1.8.0"
  required_providers {
    azurerm = {
      source  = "hashicorp/azurerm"
      version = "~> 4.40"
    }
  }
  # Local state: this is applied once by hand. The state file is not committed (.gitignore).
}

provider "azurerm" {
  features {}
  resource_provider_registrations = "none"
  subscription_id                 = var.subscription_id
}

variable "subscription_id" {
  type = string
}

variable "location" {
  type    = string
  default = "germanywestcentral"
}

variable "gitlab_url" {
  type    = string
  default = "https://gitlab.maastrichtuniversity.nl"
}

variable "gitlab_project_path" {
  type    = string
  default = "largescaleit-2026/projects/group15/invoice-processing"
}

variable "registry_name" {
  description = "Globally unique, letters and digits only"
  type        = string
  default     = "lsitgroup15invoices"
}

locals {
  tags = {
    project    = "lsit-invoice-processing"
    managed_by = "opentofu-bootstrap"
  }
}

resource "azurerm_resource_group" "shared" {
  name     = "rg-invoices-shared"
  location = var.location
  tags     = local.tags
}

resource "azurerm_user_assigned_identity" "pipeline" {
  name                = "id-invoices-pipeline"
  resource_group_name = azurerm_resource_group.shared.name
  location            = azurerm_resource_group.shared.location
  tags                = local.tags
}

# Only jobs of the main branch of this one project get a token Azure accepts.
resource "azurerm_federated_identity_credential" "gitlab_main" {
  name                = "gitlab-main"
  resource_group_name = azurerm_resource_group.shared.name
  parent_id           = azurerm_user_assigned_identity.pipeline.id
  issuer              = var.gitlab_url
  subject             = "project_path:${var.gitlab_project_path}:ref_type:branch:ref:main"
  audience            = ["api://AzureADTokenExchange"]
}

resource "azurerm_role_assignment" "pipeline_contributor" {
  scope                = "/subscriptions/${var.subscription_id}"
  role_definition_name = "Contributor"
  principal_id         = azurerm_user_assigned_identity.pipeline.principal_id
}

resource "azurerm_container_registry" "acr" {
  name                = var.registry_name
  resource_group_name = azurerm_resource_group.shared.name
  location            = azurerm_resource_group.shared.location
  sku                 = "Basic"
  admin_enabled       = true # pull credentials for the container app
  tags                = local.tags
}

# Push rights for the pipeline (Contributor alone does not include the registry data actions)
resource "azurerm_role_assignment" "pipeline_acr_push" {
  scope                = azurerm_container_registry.acr.id
  role_definition_name = "AcrPush"
  principal_id         = azurerm_user_assigned_identity.pipeline.principal_id
}

output "ARM_CLIENT_ID" {
  description = "Put into the GitLab CI/CD variable ARM_CLIENT_ID (not secret)"
  value       = azurerm_user_assigned_identity.pipeline.client_id
}

output "ARM_TENANT_ID" {
  value = azurerm_user_assigned_identity.pipeline.tenant_id
}

output "ARM_SUBSCRIPTION_ID" {
  value = var.subscription_id
}

output "registry" {
  value = azurerm_container_registry.acr.login_server
}
