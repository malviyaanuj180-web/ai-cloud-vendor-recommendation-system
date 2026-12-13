# One-click CloudWise launcher connected to local Windows MySQL 8.4
# Run in PowerShell: .\start_with_mysql.ps1

$ErrorActionPreference = "Stop"

Write-Host "====================================================" -ForegroundColor Cyan
Write-Host "  CloudWise — Local MySQL 8.4 Judge Demo Launcher" -ForegroundColor Cyan
Write-Host "====================================================" -ForegroundColor Cyan

$secPwd = Read-Host "Enter your local Windows MySQL 'root' password" -AsSecureString
$bstr = [System.Runtime.InteropServices.Marshal]::SecureStringToBSTR($secPwd)
$plainPwd = [System.Runtime.InteropServices.Marshal]::PtrToStringAuto($bstr)

$env:SPRING_PROFILES_ACTIVE = "prod"
$env:MYSQLHOST = "localhost"
$env:MYSQLPORT = "3306"
$env:MYSQLDATABASE = "cloud_recommendation_db"
$env:MYSQLUSER = "root"
$env:MYSQLPASSWORD = $plainPwd
$env:MYSQL_SSL_MODE = "DISABLED"
$env:APP_JWT_SECRET = "Y2xvdWR3aXNlLW15c3FsLWRlbW8tc2VjcmV0LWtleS0yMDI2LWp1ZGdlcw=="
$env:DEMO_USER_ENABLED = "true"

Write-Host "`nStarting CloudWise Backend on http://localhost:8080 (MySQL -> cloud_recommendation_db)..." -ForegroundColor Green
Write-Host "Open http://localhost:5173 in your browser and MySQL Workbench / CLI to show live tables!`n" -ForegroundColor Yellow

Set-Location "c:\Users\ACER\cloud-recommendation-java"
.\mvnw.cmd spring-boot:run
