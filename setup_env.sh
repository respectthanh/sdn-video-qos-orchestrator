#!/bin/bash
echo "[+] Updating System..."
sudo apt-get update

echo "[+] Installing Mininet & Open vSwitch..."
sudo apt-get install -y mininet openvswitch-switch openvswitch-testcontroller
sudo service openvswitch-switch start

echo "[+] Installing Python 3 Mininet module..."
sudo apt-get install -y python3-pip
sudo pip3 install mininet

echo "[+] Installing Quagga..."
sudo apt-get install -y quagga

echo "[+] Configuring Quagga permissions..."
# Fix: Add root to quaggavty group for VTY privilege separation
sudo usermod -a -G quaggavty root
# Create required directories
sudo mkdir -p /var/run/quagga /var/log/quagga
sudo chown quagga:quagga /var/run/quagga /var/log/quagga
sudo chmod 755 /var/run/quagga /var/log/quagga

echo "[+] Disabling AppArmor for Quagga (required for Mininet)..."
# Install apparmor-utils if not present
sudo apt-get install -y apparmor-utils
# Disable AppArmor profiles for Quagga daemons
sudo aa-disable /usr/sbin/zebra 2>/dev/null || sudo ln -sf /etc/apparmor.d/usr.sbin.zebra /etc/apparmor.d/disable/ 2>/dev/null || true
sudo aa-disable /usr/sbin/bgpd 2>/dev/null || sudo ln -sf /etc/apparmor.d/usr.sbin.bgpd /etc/apparmor.d/disable/ 2>/dev/null || true
# Reload AppArmor
sudo systemctl reload apparmor 2>/dev/null || true

echo "[+] Installing Java 11 (For ONOS)..."
sudo apt-get install -y openjdk-11-jdk

echo "[+] Installing Tools (Iperf3, TCPDump)..."
sudo apt-get install -y iperf3 tcpdump net-tools

echo "[+] Cleaning up Mininet..."
sudo mn -c

echo "[SUCCESS] Environment is ready!"