$projectDirectory = (Resolve-Path $PSScriptRoot).Path
$wrapperJar = Join-Path $projectDirectory '.mvn\wrapper\maven-wrapper.jar'

if (-not (Test-Path $wrapperJar)) {
    throw "Maven Wrapper JAR is missing: $wrapperJar"
}

& java "-Dmaven.multiModuleProjectDirectory=$projectDirectory" "-classpath" $wrapperJar `
    "org.apache.maven.wrapper.MavenWrapperMain" @args
exit $LASTEXITCODE
