output "app_url" {
  description = "Public HTTPS address of the service"
  value       = "https://${azurerm_container_app.app.ingress[0].fqdn}"
}

output "gitlab_redirect_uri" {
  description = "Add this once as redirect URI of the GitLab application"
  value       = "https://${azurerm_container_app.app.ingress[0].fqdn}/login/oauth2/code/gitlab"
}

output "resource_group" {
  value = azurerm_resource_group.main.name
}

output "registry" {
  description = "Login server of the container registry"
  value       = data.azurerm_container_registry.acr.login_server
}
