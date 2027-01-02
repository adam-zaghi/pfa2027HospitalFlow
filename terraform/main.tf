terraform {
  required_version = ">= 1.5.0"
  required_providers {
    docker = {
      source  = "kreuzwerker/docker"
      version = "~> 3.0.2"
    }
  }
}

provider "docker" {}

resource "docker_image" "preview" {
  name         = "nginx:1.27-alpine"
  keep_locally = true
}

resource "docker_container" "preview" {
  name  = "hospitalflow-terraform-preview"
  image = docker_image.preview.image_id
  upload {
    file    = "/usr/share/nginx/html/index.html"
    content = "<h1>HospitalFlow</h1><p>Aperçu DevOps isolé, créé par Terraform.</p>"
  }
  ports {
    internal = 80
    external = var.preview_port
    ip       = "127.0.0.1"
  }
}

variable "preview_port" {
  description = "Port local pour l'aperçu Terraform isolé."
  type        = number
  default     = 8099
  validation {
    condition     = var.preview_port >= 1024 && var.preview_port <= 65535
    error_message = "Le port doit être compris entre 1024 et 65535."
  }
}

output "preview_url" {
  value = "http://localhost:${var.preview_port}/"
}
