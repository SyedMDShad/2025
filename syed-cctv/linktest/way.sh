#!/bin/bash
# Shuts the straight way between two apps on one test phone (no UDP but names, no TCP to its own address), or opens it again.
adb root >/dev/null; sleep 3; adb wait-for-device
if [ "$1" = shut ]; then
  adb shell "for t in iptables ip6tables; do \$t -F OUTPUT; done; iptables -A OUTPUT -p udp ! --dport 53 -j DROP; ip6tables -A OUTPUT -p udp ! --dport 53 -j DROP
    iptables -A OUTPUT -o lo -p tcp --dport 18097 -j ACCEPT; iptables -A OUTPUT -o lo -p tcp --sport 18097 -j ACCEPT
    iptables -A OUTPUT -o lo -p tcp ! -d 127.0.0.1 -j DROP; ip6tables -A OUTPUT -o lo -p tcp -j DROP; iptables -L OUTPUT -n | wc -l"
else adb shell "iptables -F OUTPUT; ip6tables -F OUTPUT"; fi
