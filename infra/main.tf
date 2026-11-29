# Everything the invoice service needs on Azure:
#   resource group -> PostgreSQL flexible server + database -> container app environment -> container app

resource "random_string" "suffix" {
  length  = 6
  upper   = false
  special = false
}

resource "random_password" "db" {
  length           = 32
  special          = true
  override_special = "-_"
}

locals {
  base = "${var.name}-${random_string.suffix.result}"
  tags = {
    project    = "lsit-invoice-processing"
    managed_by = "opentofu"
  }
}

resource "azurerm_resource_group" "main" {
  name     = "rg-${local.base}"
  location = var.location
  tags     = local.tags
}

# ---- Image registry -------------------------------------------------------------------
# Created once by infra/bootstrap (together with the identity the pipeline logs in as).
# The GitLab registry of the university is only reachable from inside the university network,
# so Azure could not pull from it; the registry lives in Azure instead.

data "azurerm_container_registry" "acr" {
  name                = var.registry_name
  resource_group_name = var.shared_resource_group
}

# ---- Database (the stateful part) ---------------------------------------------------------

resource "azurerm_postgresql_flexible_server" "db" {
  name                          = "psql-${local.base}"
  resource_group_name           = azurerm_resource_group.main.name
  location                      = var.db_location
  version                       = "16"
  sku_name                      = "B_Standard_B1ms" # smallest burstable size, enough for the demo
  storage_mb                    = 32768
  backup_retention_days         = 7
  administrator_login           = "invoicesadmin"
  administrator_password        = random_password.db.result
  public_network_access_enabled = true
  tags                          = local.tags

  lifecycle {
    # Azure picks a zone on creation; do not try to move the server on every run
    ignore_changes = [zone]
  }
}

resource "azurerm_postgresql_flexible_server_database" "invoices" {
  name      = "invoices"
  server_id = azurerm_postgresql_flexible_server.db.id
  charset   = "UTF8"
  collation = "en_US.utf8"
}

# 0.0.0.0 - 0.0.0.0 is Azure's notation for "services inside Azure", which includes our container app.
resource "azurerm_postgresql_flexible_server_firewall_rule" "azure_services" {
  name             = "allow-azure-services"
  server_id        = azurerm_postgresql_flexible_server.db.id
  start_ip_address = "0.0.0.0"
  end_ip_address   = "0.0.0.0"
}

# ---- Container (the stateless part) -------------------------------------------------------

resource "azurerm_container_app_environment" "main" {
  name                = "cae-${local.base}"
  resource_group_name = azurerm_resource_group.main.name
  location            = azurerm_resource_group.main.location
  tags                = local.tags

  # Azure adds a "Consumption" workload profile by itself. Without this, every plan
  # would try to remove it again and the second run would not be a no-op.
  lifecycle {
    ignore_changes = [workload_profile]
  }
}

resource "azurerm_container_app" "app" {
  name                         = "ca-${local.base}"
  resource_group_name          = azurerm_resource_group.main.name
  container_app_environment_id = azurerm_container_app_environment.main.id
  revision_mode                = "Single"
  workload_profile_name        = "Consumption" # Azure sets this anyway; written out so the plan stays empty
  tags                         = local.tags

  registry {
    server               = data.azurerm_container_registry.acr.login_server
    username             = data.azurerm_container_registry.acr.admin_username
    password_secret_name = "registry-password"
  }

  secret {
    name  = "registry-password"
    value = data.azurerm_container_registry.acr.admin_password
  }
  secret {
    name  = "db-password"
    value = random_password.db.result
  }
  secret {
    name  = "gitlab-client-secret"
    value = var.gitlab_client_secret
  }

  ingress {
    external_enabled = true # public HTTPS address; Azure handles the certificate
    target_port      = 8080
    transport        = "http" # what Azure stores for "auto" with an HTTP app; "auto" showed up as a change on every plan
    traffic_weight {
      latest_revision = true
      percentage      = 100
    }
  }

  template {
    min_replicas = var.min_replicas
    max_replicas = var.max_replicas

    # Add instances when one instance has more than 50 requests in flight
    http_scale_rule {
      name                = "http-load"
      concurrent_requests = "50"
    }

    container {
      name   = "invoice-service"
      image  = "${data.azurerm_container_registry.acr.login_server}/invoice-processing:${var.image_tag}"
      cpu    = 0.5
      memory = "1Gi"

      env {
        name  = "DB_URL"
        value = "jdbc:postgresql://${azurerm_postgresql_flexible_server.db.fqdn}:5432/${azurerm_postgresql_flexible_server_database.invoices.name}?sslmode=require"
      }
      env {
        name  = "DB_USER"
        value = azurerm_postgresql_flexible_server.db.administrator_login
      }
      env {
        name        = "DB_PASSWORD"
        secret_name = "db-password"
      }
      env {
        name  = "GITLAB_URL"
        value = var.gitlab_url
      }
      env {
        name  = "GITLAB_CLIENT_ID"
        value = var.gitlab_client_id
      }
      env {
        name        = "GITLAB_CLIENT_SECRET"
        secret_name = "gitlab-client-secret"
      }
      env {
        name  = "GITLAB_ROLE_GROUP_PREFIX"
        value = var.gitlab_role_group_prefix
      }
      env {
        name  = "APPROVAL_LIMIT"
        value = var.approval_limit
      }
      env {
        name  = "DEMO_DATA"
        value = tostring(var.demo_data)
      }
      env {
        name  = "DEMO_SUPPLIER_A_GITLAB_ID"
        value = var.demo_supplier_a_gitlab_id
      }
      env {
        name  = "DEMO_SUPPLIER_B_GITLAB_ID"
        value = var.demo_supplier_b_gitlab_id
      }
      env {
        name  = "APP_VERSION"
        value = var.image_tag
      }

      startup_probe {
        transport               = "HTTP"
        port                    = 8080
        path                    = "/actuator/health/liveness"
        interval_seconds        = 5
        failure_count_threshold = 30
      }
      liveness_probe {
        transport = "HTTP"
        port      = 8080
        path      = "/actuator/health/liveness"
      }
      readiness_probe {
        transport = "HTTP"
        port      = 8080
        path      = "/actuator/health/readiness"
      }
    }
  }

  # These values are set by us but read back differently by the Azure API (empty or 0),
  # so without this every plan would show them as changed even when nothing changed.
  lifecycle {
    ignore_changes = [
      ingress[0].traffic_weight,
      template[0].cooldown_period_in_seconds,
      template[0].polling_interval_in_seconds,
      # The provider reads the probes back with transport or path missing, a different one on each run.
      # We ignore the probe blocks as a whole; a changed probe has to be applied with -replace once.
      template[0].container[0].startup_probe,
      template[0].container[0].liveness_probe,
      template[0].container[0].readiness_probe,
    ]
  }
}
