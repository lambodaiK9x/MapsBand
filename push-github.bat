@echo off
cd /d "F:\MapsBand"

if not exist ".git" (
    git init
    git branch -M main
)

git remote remove origin >nul 2>&1
git remote add origin https://github.com/lambodaiK9x/MapsBand.git

git add .
git commit -m "Update MapsBand"
git push -u origin main

pause