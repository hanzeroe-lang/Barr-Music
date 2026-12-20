cd C:\Projects\DolbyMusic
.\gradlew.bat :app:assembleProdRelease --console=plain 2>&1 | Out-File -Encoding UTF8 build_log.txt
findstr /i "error\|Error" build_log.txt | head -30