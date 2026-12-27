Get-Command git,java,javac,node,npm.cmd,docker
node -e "console.log('RAM free',require('os').freemem(),'Disk blocks free',require('fs').statfsSync('.').bavail)"
netstat -an | Select-String ':(5173|8080|5432|7687|7474) '
docker version