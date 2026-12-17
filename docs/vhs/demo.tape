Output docs/assets/demo.gif

Set Shell "bash"
Set FontSize 14
Set Width 1100
Set Height 640
Set Padding 20
Set Theme "Catppuccin Mocha"
Set TypingSpeed 40ms

Type "# Bedrock Document Vault: S3 + Java Lambda + AWS Bedrock + RDS + Angular"
Enter
Sleep 800ms

Type "ls -1"
Enter
Sleep 1.2s

Type "terraform -chdir=infra validate"
Enter
Sleep 2s

Type "mvn -B -q -f lambda/pom.xml test -Dtest=BedrockSummarizerServiceTest,DocumentSummarizerHandlerTest"
Enter
Sleep 8s

Type "echo 'Lambda Bedrock summarization & Terraform infrastructure verified!'"
Enter
Sleep 2s
