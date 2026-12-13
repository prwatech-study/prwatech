terraform {
  required_version = ">= 1.5"
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.0"
    }
  }
}

provider "aws" {
  region = var.aws_region
}

variable "aws_region" {
  type    = string
  default = "ap-south-1"
}

variable "bucket_name" {
  type        = string
  description = "S3 bucket for assessment proctoring stills and video segments"
  default     = "skillama-proctoring-media"
}

variable "java_role_name" {
  type        = string
  description = "IAM role name used by the prwatech Java API (EC2/ECS task role)"
  default     = ""
}

resource "aws_s3_bucket" "proctoring" {
  bucket = var.bucket_name

  tags = {
    Name    = "skillama-proctoring-media"
    Purpose = "assessment-integrity"
  }
}

resource "aws_s3_bucket_public_access_block" "proctoring" {
  bucket = aws_s3_bucket.proctoring.id

  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_s3_bucket_server_side_encryption_configuration" "proctoring" {
  bucket = aws_s3_bucket.proctoring.id
  rule {
    apply_server_side_encryption_by_default {
      sse_algorithm = "AES256"
    }
  }
}

resource "aws_s3_bucket_lifecycle_configuration" "proctoring" {
  bucket = aws_s3_bucket.proctoring.id

  rule {
    id     = "expire-after-90-days"
    status = "Enabled"

    filter {
      prefix = "proctoring/"
    }

    expiration {
      days = 90
    }
  }
}

# Optional: attach S3 access to the Java API role when name is provided.
data "aws_iam_role" "java" {
  count = var.java_role_name != "" ? 1 : 0
  name  = var.java_role_name
}

resource "aws_iam_role_policy" "java_proctoring_s3" {
  count = var.java_role_name != "" ? 1 : 0
  name  = "skillama-proctoring-s3"
  role  = data.aws_iam_role.java[0].id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Effect = "Allow"
        Action = [
          "s3:PutObject",
          "s3:GetObject",
          "s3:DeleteObject",
          "s3:ListBucket"
        ]
        Resource = [
          aws_s3_bucket.proctoring.arn,
          "${aws_s3_bucket.proctoring.arn}/*"
        ]
      }
    ]
  })
}

output "proctoring_bucket" {
  value = aws_s3_bucket.proctoring.bucket
}

output "proctoring_bucket_arn" {
  value = aws_s3_bucket.proctoring.arn
}
