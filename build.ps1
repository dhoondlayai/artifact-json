$ErrorActionPreference = "Stop"

# artifact-json requires JDK 25. Set JAVA_HOME to a JDK 25 installation, or
# make sure the `java` on PATH is JDK 25, before running this script.
try {
    $javaVersion = (& java -version 2>&1 | Select-Object -First 1)
    if ($javaVersion -notmatch '"25') {
        Write-Warning "JDK 25 is required but the active java is: $javaVersion"
        Write-Warning "Set JAVA_HOME to a JDK 25 installation and try again."
    }
} catch {
    Write-Warning "Could not run 'java'. Set JAVA_HOME to a JDK 25 installation."
}

Write-Host "Building project using Maven Wrapper..." -ForegroundColor Cyan

# Use the Maven wrapper cmd file directly with the remaining args.
.\mvnw.cmd $args
