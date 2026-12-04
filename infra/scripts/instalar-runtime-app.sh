#!/usr/bin/env bash
# EC2-2 (BFF), EC2-3 y EC2-4 (Ubuntu 24.04): Java 21, Maven, cliente MySQL, git. Crea /opt/mesatech.
set -euo pipefail
sudo apt-get update
sudo apt-get install -y openjdk-21-jdk-headless maven mysql-client git unzip
sudo mkdir -p /opt/mesatech/logs
sudo chown -R "$USER":"$USER" /opt/mesatech
java -version; mvn -version; mysql --version
