# Only for running tofu by hand. The pipeline passes the same values as TF_VAR_* variables.
subscription_id          = "00000000-0000-0000-0000-000000000000"
image                    = "registry.gitlab.maastrichtuniversity.nl/largescaleit-2026/projects/group15/invoice-processing:abc1234"
registry_server          = "registry.gitlab.maastrichtuniversity.nl"
registry_username        = "gitlab+deploy-token-1"
registry_password        = "..."
gitlab_client_id         = "..."
gitlab_client_secret     = "..."
gitlab_role_group_prefix = "largescaleit-2026/projects/group15"
