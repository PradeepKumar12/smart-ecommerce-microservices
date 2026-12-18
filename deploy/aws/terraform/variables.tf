# NOT APPLIED. Documentation example; never run terraform apply.
variable "aws_region" {
  description = "AWS region to use if this example is reviewed in the future."
  type        = string
}

variable "name_prefix" {
  description = "Prefix used for example resource names."
  type        = string
  default     = "smart-ecommerce"

  validation {
    condition     = can(regex("^[a-z0-9][a-z0-9-]{1,39}$", var.name_prefix))
    error_message = "name_prefix must contain 2-40 lowercase letters, digits, or hyphens and start with a letter or digit."
  }
}

variable "tags" {
  description = "Tags for the project, owner and expiry date in a reviewed future design."
  type        = map(string)
}
