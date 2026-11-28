terraform {
  required_version = ">= 1.8.0"

  required_providers {
    azurerm = {
      source  = "hashicorp/azurerm"
      version = "~> 4.40"
    }
    random = {
      source  = "hashicorp/random"
      version = "~> 3.7"
    }
  }

  # State is kept by GitLab (Operate > Terraform states). The address and the credentials are
  # passed by the pipeline with -backend-config, so nothing secret is written here.
  backend "http" {}
}

provider "azurerm" {
  features {}
  # Student subscriptions often may not register resource providers; we register nothing ourselves.
  resource_provider_registrations = "none"
  subscription_id                 = var.subscription_id
}
