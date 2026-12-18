param(
    [ValidateSet('kind', 'minikube')]
    [string]$Cluster = 'kind'
)

$ErrorActionPreference = 'Stop'
$repositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$javaServices = @(
    'api-gateway',
    'auth-user-service',
    'product-service',
    'inventory-service',
    'order-service',
    'payment-service',
    'notification-service'
)
$images = @()

Push-Location $repositoryRoot
try {
    foreach ($service in $javaServices) {
        $image = "smart-ecommerce/${service}:local"
        docker build -t $image -f "services/${service}/Dockerfile" .
        if ($LASTEXITCODE -ne 0) {
            throw "Docker image build failed for $service."
        }
        $images += $image
    }

    $frontendImage = 'smart-ecommerce/frontend:local'
    docker build -t $frontendImage -f frontend/Dockerfile frontend
    if ($LASTEXITCODE -ne 0) {
        throw 'Docker image build failed for frontend.'
    }
    $images += $frontendImage

    if ($Cluster -eq 'kind') {
        kind load docker-image --name smart-ecommerce $images
    }
    else {
        foreach ($image in $images) {
            minikube image load $image
            if ($LASTEXITCODE -ne 0) {
                throw "Failed to load $image into minikube."
            }
        }
    }
    if ($LASTEXITCODE -ne 0) {
        throw "Failed to load images into $Cluster."
    }

    Write-Output "Built and loaded $($images.Count) images into $Cluster."
}
finally {
    Pop-Location
}
