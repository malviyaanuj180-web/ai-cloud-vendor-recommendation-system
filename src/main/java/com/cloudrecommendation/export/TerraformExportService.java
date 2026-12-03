package com.cloudrecommendation.export;

import com.cloudrecommendation.catalog.ProviderCatalog;
import com.cloudrecommendation.catalog.ProviderProfile;
import com.cloudrecommendation.recommendation.RecommendationEngine;
import com.cloudrecommendation.recommendation.RecommendationRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Locale;

/**
 * Generates clean, runnable starter Terraform ({@code main.tf}) configurations for each of the
 * 8 supported cloud providers, sized to the user's workload requirements.
 */
@Service
public class TerraformExportService {

    private final ProviderCatalog catalog;
    private final RecommendationEngine engine;

    public TerraformExportService(ProviderCatalog catalog, RecommendationEngine engine) {
        this.catalog = catalog;
        this.engine = engine;
    }

    public record GeneratedTerraform(String filename, String content) {
    }

    public GeneratedTerraform generate(String providerIdOrName, RecommendationRequest rawRequest) {
        ProviderProfile provider = catalog.require(providerIdOrName);
        RecommendationRequest req = engine.normalise(rawRequest);
        String regionCode = defaultRegionCode(provider.id(), req.region());

        String header = """
                # ==============================================================================
                # CloudWise Starter Infrastructure Template (%s)
                # Generated: %s
                # Workload : %s | Priority: %s | Commitment: %s
                # Sizing   : %d vCPU, %d GB RAM, %d GB Storage | Target Budget: $%.0f/mo
                #
                # Usage:
                #   terraform init
                #   terraform plan
                #   terraform apply
                # Note: Review instance types, networking and security rules before production.
                # ==============================================================================

                """.formatted(
                provider.name(), Instant.now(), req.workload(), req.priority(), req.commitment(),
                req.cpu(), req.ram(), req.storage(), req.budget());

        String body = switch (provider.id()) {
            case "aws" -> awsTemplate(req, regionCode);
            case "azure" -> azureTemplate(req, regionCode);
            case "gcp" -> gcpTemplate(req, regionCode);
            case "digitalocean" -> digitalOceanTemplate(req, regionCode);
            case "oci" -> ociTemplate(req, regionCode);
            case "linode" -> linodeTemplate(req, regionCode);
            case "alibaba" -> alibabaTemplate(req, regionCode);
            case "ibm" -> ibmTemplate(req, regionCode);
            default -> throw new IllegalArgumentException("Terraform export is not supported for " + provider.id());
        };

        return new GeneratedTerraform("cloudwise-" + provider.id() + "-main.tf", header + body);
    }

    private String awsTemplate(RecommendationRequest req, String region) {
        String instanceType = awsInstanceType(req.cpu(), req.ram(), req.workload());
        return """
                terraform {
                  required_version = ">= 1.6.0"
                  required_providers {
                    aws = {
                      source  = "hashicorp/aws"
                      version = "~> 5.0"
                    }
                  }
                }

                provider "aws" {
                  region = var.region
                }

                variable "region" {
                  type    = string
                  default = "%s"
                }

                variable "project_name" {
                  type    = string
                  default = "cloudwise-app"
                }

                data "aws_ami" "ubuntu" {
                  most_recent = true
                  owners      = ["099720109477"] # Canonical
                  filter {
                    name   = "name"
                    values = ["ubuntu/images/hvm-ssd-gp3/ubuntu-noble-24.04-amd64-server-*"]
                  }
                }

                resource "aws_security_group" "app" {
                  name        = "${var.project_name}-sg"
                  description = "Allow HTTP/HTTPS inbound traffic"

                  ingress {
                    from_port   = 443
                    to_port     = 443
                    protocol    = "tcp"
                    cidr_blocks = ["0.0.0.0/0"]
                  }

                  egress {
                    from_port   = 0
                    to_port     = 0
                    protocol    = "-1"
                    cidr_blocks = ["0.0.0.0/0"]
                  }
                }

                resource "aws_instance" "app" {
                  ami                    = data.aws_ami.ubuntu.id
                  instance_type          = "%s"
                  vpc_security_group_ids = [aws_security_group.app.id]

                  root_block_device {
                    volume_size = %d
                    volume_type = "gp3"
                    encrypted   = true
                  }

                  tags = {
                    Name      = "${var.project_name}-compute"
                    Workload  = "%s"
                    ManagedBy = "CloudWise"
                  }
                }

                resource "aws_s3_bucket" "assets" {
                  bucket_prefix = "${var.project_name}-assets-"
                  tags = {
                    ManagedBy = "CloudWise"
                  }
                }

                output "instance_id" {
                  value = aws_instance.app.id
                }

                output "assets_bucket" {
                  value = aws_s3_bucket.assets.bucket
                }
                """.formatted(region, instanceType, Math.max(20, req.storage()), req.workload());
    }

    private String azureTemplate(RecommendationRequest req, String region) {
        String vmSize = req.cpu() <= 2 ? "Standard_B2s" : req.cpu() <= 4 ? "Standard_D4s_v5"
                : req.cpu() <= 8 ? "Standard_D8s_v5" : "Standard_D16s_v5";
        return """
                terraform {
                  required_version = ">= 1.6.0"
                  required_providers {
                    azurerm = {
                      source  = "hashicorp/azurerm"
                      version = "~> 4.0"
                    }
                  }
                }

                provider "azurerm" {
                  features {}
                }

                variable "location" {
                  type    = string
                  default = "%s"
                }

                variable "project_name" {
                  type    = string
                  default = "cloudwise-app"
                }

                resource "azurerm_resource_group" "main" {
                  name     = "${var.project_name}-rg"
                  location = var.location
                }

                resource "azurerm_virtual_network" "main" {
                  name                = "${var.project_name}-vnet"
                  address_space       = ["10.0.0.0/16"]
                  location            = azurerm_resource_group.main.location
                  resource_group_name = azurerm_resource_group.main.name
                }

                resource "azurerm_subnet" "app" {
                  name                 = "app-subnet"
                  resource_group_name  = azurerm_resource_group.main.name
                  virtual_network_name = azurerm_virtual_network.main.name
                  address_prefixes     = ["10.0.1.0/24"]
                }

                resource "azurerm_network_interface" "app" {
                  name                = "${var.project_name}-nic"
                  location            = azurerm_resource_group.main.location
                  resource_group_name = azurerm_resource_group.main.name

                  ip_configuration {
                    name                          = "internal"
                    subnet_id                     = azurerm_subnet.app.id
                    private_ip_address_allocation = "Dynamic"
                  }
                }

                resource "azurerm_linux_virtual_machine" "app" {
                  name                = "${var.project_name}-vm"
                  resource_group_name = azurerm_resource_group.main.name
                  location            = azurerm_resource_group.main.location
                  size                = "%s"
                  admin_username      = "azureuser"
                  network_interface_ids = [azurerm_network_interface.app.id]

                  os_disk {
                    caching              = "ReadWrite"
                    storage_account_type = "Premium_LRS"
                    disk_size_gb         = %d
                  }

                  source_image_reference {
                    publisher = "Canonical"
                    offer     = "ubuntu-24_04-lts"
                    sku       = "server"
                    version   = "latest"
                  }

                  # Add admin_ssh_key block before running terraform apply.
                }
                """.formatted(region, vmSize, Math.max(30, req.storage()));
    }

    private String gcpTemplate(RecommendationRequest req, String region) {
        String machineType = req.cpu() <= 2 ? "e2-standard-2" : req.cpu() <= 4 ? "e2-standard-4"
                : req.cpu() <= 8 ? "n2-standard-8" : "n2-standard-16";
        return """
                terraform {
                  required_version = ">= 1.6.0"
                  required_providers {
                    google = {
                      source  = "hashicorp/google"
                      version = "~> 6.0"
                    }
                  }
                }

                variable "project_id" {
                  type        = string
                  description = "Your GCP project ID"
                }

                variable "region" {
                  type    = string
                  default = "%s"
                }

                provider "google" {
                  project = var.project_id
                  region  = var.region
                }

                resource "google_compute_instance" "app" {
                  name         = "cloudwise-app"
                  machine_type = "%s"
                  zone         = "${var.region}-a"

                  boot_disk {
                    initialize_params {
                      image = "debian-cloud/debian-12"
                      size  = %d
                      type  = "pd-balanced"
                    }
                  }

                  network_interface {
                    network = "default"
                    access_config {}
                  }

                  labels = {
                    managed_by = "cloudwise"
                  }
                }

                resource "google_storage_bucket" "assets" {
                  name                        = "${var.project_id}-cloudwise-assets"
                  location                    = var.region
                  uniform_bucket_level_access = true
                }
                """.formatted(region, machineType, Math.max(20, req.storage()));
    }

    private String digitalOceanTemplate(RecommendationRequest req, String region) {
        String size = req.cpu() <= 2 ? "s-2vcpu-4gb" : req.cpu() <= 4 ? "s-4vcpu-8gb"
                : req.cpu() <= 8 ? "s-8vcpu-16gb" : "c-16";
        return """
                terraform {
                  required_version = ">= 1.6.0"
                  required_providers {
                    digitalocean = {
                      source  = "digitalocean/digitalocean"
                      version = "~> 2.40"
                    }
                  }
                }

                variable "do_token" {
                  type      = string
                  sensitive = true
                }

                provider "digitalocean" {
                  token = var.do_token
                }

                resource "digitalocean_droplet" "app" {
                  image  = "ubuntu-24-04-x64"
                  name   = "cloudwise-app"
                  region = "%s"
                  size   = "%s"
                  tags   = ["cloudwise"]
                }

                resource "digitalocean_volume" "data" {
                  region                  = "%s"
                  name                    = "cloudwise-data"
                  size                    = %d
                  initial_filesystem_type = "ext4"
                }

                resource "digitalocean_volume_attachment" "attach" {
                  droplet_id = digitalocean_droplet.app.id
                  volume_id  = digitalocean_volume.data.id
                }
                """.formatted(region, size, region, Math.max(20, req.storage()));
    }

    private String ociTemplate(RecommendationRequest req, String region) {
        int ocpus = Math.max(1, (int) Math.ceil(req.cpu() / 2.0));
        return """
                terraform {
                  required_version = ">= 1.6.0"
                  required_providers {
                    oci = {
                      source  = "oracle/oci"
                      version = "~> 6.0"
                    }
                  }
                }

                variable "compartment_ocid" { type = string }
                variable "subnet_ocid"      { type = string }
                variable "image_ocid"       { type = string }
                variable "availability_domain" { type = string }

                provider "oci" {
                  region = "%s"
                }

                resource "oci_core_instance" "app" {
                  availability_domain = var.availability_domain
                  compartment_id      = var.compartment_ocid
                  display_name        = "cloudwise-app"
                  shape               = "VM.Standard.E4.Flex"

                  shape_config {
                    ocpus         = %d
                    memory_in_gbs = %d
                  }

                  source_details {
                    source_type             = "image"
                    source_id               = var.image_ocid
                    boot_volume_size_in_gbs = %d
                  }

                  create_vnic_details {
                    subnet_id = var.subnet_ocid
                  }
                }
                """.formatted(region, ocpus, Math.max(4, req.ram()), Math.max(50, req.storage()));
    }

    private String linodeTemplate(RecommendationRequest req, String region) {
        String type = req.cpu() <= 2 ? "g6-standard-2" : req.cpu() <= 4 ? "g6-standard-4"
                : req.cpu() <= 8 ? "g6-standard-8" : "g6-standard-16";
        return """
                terraform {
                  required_version = ">= 1.6.0"
                  required_providers {
                    linode = {
                      source  = "linode/linode"
                      version = "~> 2.25"
                    }
                  }
                }

                variable "linode_token" {
                  type      = string
                  sensitive = true
                }

                provider "linode" {
                  token = var.linode_token
                }

                resource "linode_instance" "app" {
                  label  = "cloudwise-app"
                  image  = "linode/ubuntu24.04"
                  region = "%s"
                  type   = "%s"
                  tags   = ["cloudwise"]
                }

                resource "linode_volume" "data" {
                  label     = "cloudwise-data"
                  region    = "%s"
                  size      = %d
                  linode_id = linode_instance.app.id
                }
                """.formatted(region, type, region, Math.max(20, req.storage()));
    }

    private String alibabaTemplate(RecommendationRequest req, String region) {
        String instanceType = req.cpu() <= 2 ? "ecs.c7.large" : req.cpu() <= 4 ? "ecs.c7.xlarge"
                : req.cpu() <= 8 ? "ecs.c7.2xlarge" : "ecs.c7.4xlarge";
        return """
                terraform {
                  required_version = ">= 1.6.0"
                  required_providers {
                    alicloud = {
                      source  = "aliyun/alicloud"
                      version = "~> 1.230"
                    }
                  }
                }

                provider "alicloud" {
                  region = "%s"
                }

                variable "vswitch_id"        { type = string }
                variable "security_group_id" { type = string }

                resource "alicloud_instance" "app" {
                  instance_name        = "cloudwise-app"
                  image_id             = "ubuntu_24_04_x64_20G_alibase_20240812.vhd"
                  instance_type        = "%s"
                  vswitch_id           = var.vswitch_id
                  security_groups      = [var.security_group_id]
                  system_disk_category = "cloud_essd"
                  system_disk_size     = %d
                }
                """.formatted(region, instanceType, Math.max(40, req.storage()));
    }

    private String ibmTemplate(RecommendationRequest req, String region) {
        String profile = req.cpu() <= 2 ? "bx2-2x8" : req.cpu() <= 4 ? "bx2-4x16"
                : req.cpu() <= 8 ? "bx2-8x32" : "bx2-16x64";
        return """
                terraform {
                  required_version = ">= 1.6.0"
                  required_providers {
                    ibm = {
                      source  = "IBM-Cloud/ibm"
                      version = "~> 1.68"
                    }
                  }
                }

                provider "ibm" {
                  region = "%s"
                }

                variable "vpc_id"    { type = string }
                variable "subnet_id" { type = string }
                variable "image_id"  { type = string }

                resource "ibm_is_instance" "app" {
                  name    = "cloudwise-app"
                  vpc     = var.vpc_id
                  zone    = "%s-1"
                  profile = "%s"
                  image   = var.image_id

                  primary_network_interface {
                    subnet = var.subnet_id
                  }
                }

                resource "ibm_is_volume" "data" {
                  name     = "cloudwise-data"
                  profile  = "general-purpose"
                  zone     = "%s-1"
                  capacity = %d
                }
                """.formatted(region, region, profile, region, Math.max(20, req.storage()));
    }

    private String awsInstanceType(int cpu, int ram, String workload) {
        if ("Machine Learning".equals(workload)) {
            return cpu <= 4 ? "g5.xlarge" : "g5.2xlarge";
        }
        boolean memoryHeavy = ram >= cpu * 4;
        if (cpu <= 2) return memoryHeavy ? "r7i.large" : "t3.medium";
        if (cpu <= 4) return memoryHeavy ? "r7i.xlarge" : "m7i.xlarge";
        if (cpu <= 8) return memoryHeavy ? "r7i.2xlarge" : "m7i.2xlarge";
        return memoryHeavy ? "r7i.4xlarge" : "m7i.4xlarge";
    }

    private String defaultRegionCode(String providerId, String area) {
        String a = area == null ? "global" : area.toLowerCase(Locale.ROOT);
        return switch (providerId) {
            case "aws" -> switch (a) {
                case "india" -> "ap-south-1";
                case "europe" -> "eu-central-1";
                case "asia pacific" -> "ap-southeast-1";
                default -> "us-east-1";
            };
            case "azure" -> switch (a) {
                case "india" -> "centralindia";
                case "europe" -> "westeurope";
                case "asia pacific" -> "southeastasia";
                default -> "eastus";
            };
            case "gcp" -> switch (a) {
                case "india" -> "asia-south1";
                case "europe" -> "europe-west3";
                case "asia pacific" -> "asia-southeast1";
                default -> "us-central1";
            };
            case "digitalocean" -> switch (a) {
                case "india" -> "blr1";
                case "europe" -> "fra1";
                case "asia pacific" -> "sgp1";
                default -> "nyc3";
            };
            case "oci" -> switch (a) {
                case "india" -> "ap-mumbai-1";
                case "europe" -> "eu-frankfurt-1";
                case "asia pacific" -> "ap-singapore-1";
                default -> "us-ashburn-1";
            };
            case "linode" -> switch (a) {
                case "india" -> "in-maa";
                case "europe" -> "eu-central";
                case "asia pacific" -> "ap-south";
                default -> "us-east";
            };
            case "alibaba" -> switch (a) {
                case "europe" -> "eu-central-1";
                case "north america" -> "us-west-1";
                default -> "ap-southeast-1";
            };
            case "ibm" -> switch (a) {
                case "india" -> "in-che";
                case "europe" -> "eu-de";
                case "asia pacific" -> "jp-tok";
                default -> "us-south";
            };
            default -> "us-east-1";
        };
    }
}
