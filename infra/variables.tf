variable "subscription_id" {
  description = "Azure subscription to deploy into"
  type        = string
}

variable "location" {
  description = "Azure region. Azure for Students allows only a few regions, and PostgreSQL flexible server is not offered to it in germanywestcentral."
  type        = string
  default     = "switzerlandnorth"
}

variable "db_location" {
  description = "Region for the PostgreSQL server. Azure for Students had no B1ms capacity in the other allowed regions, so the database lives in denmarkeast while the app stays in switzerlandnorth."
  type        = string
  default     = "denmarkeast"
}

variable "name" {
  description = "Prefix for all resource names"
  type        = string
  default     = "invoices"
}

variable "image_tag" {
  description = "Tag of the image in the registry: the commit id (set by the pipeline)"
  type        = string
}

variable "shared_resource_group" {
  description = "Resource group of the bootstrap (identity and registry)"
  type        = string
  default     = "rg-invoices-shared"
}

variable "registry_name" {
  description = "Name of the Azure Container Registry (globally unique, letters and digits only). The pipeline pushes to <name>.azurecr.io"
  type        = string
  default     = "lsitgroup15invoices"
}

variable "gitlab_url" {
  type    = string
  default = "https://gitlab.maastrichtuniversity.nl"
}

variable "gitlab_client_id" {
  type      = string
  sensitive = true
}

variable "gitlab_client_secret" {
  type      = string
  sensitive = true
}

variable "gitlab_role_group_prefix" {
  description = "Full path of the GitLab group that contains the role subgroups"
  type        = string
}

variable "approval_limit" {
  description = "R7: invoices up to this amount are approved and paid automatically"
  type        = string
  default     = "5000.00"
}

variable "demo_data" {
  type    = bool
  default = true
}

variable "demo_supplier_a_gitlab_id" {
  type    = string
  default = ""
}

variable "demo_supplier_b_gitlab_id" {
  type    = string
  default = ""
}

variable "min_replicas" {
  description = "Instances that always run. Sessions are in PostgreSQL, so more than one is fine."
  type        = number
  default     = 1
}

variable "max_replicas" {
  type    = number
  default = 3
}
