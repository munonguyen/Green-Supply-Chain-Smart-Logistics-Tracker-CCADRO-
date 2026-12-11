#!/bin/sh
set -eu
test "${MODSEC_AUDIT_ENGINE:-Off}" = Off && exit 0
# Fail startup on an unsafe logging override rather than creating raw audit files.
test "${MODSEC_AUDIT_LOG}" = /tmp/verdant-waf-audit.fifo
test "${MODSEC_AUDIT_LOG_PARTS}" = AHZ
test "${MODSEC_AUDIT_LOG_TYPE}" = Serial
test "${MODSEC_AUDIT_LOG_FORMAT}" = Native
test -r /etc/nginx/waf-audit.awk
awk -W interactive -f /etc/nginx/waf-audit.awk < /dev/null > /dev/null
umask 077
if [ ! -p /tmp/verdant-waf-audit.fifo ]; then mkfifo /tmp/verdant-waf-audit.fifo; fi
# The pinned Debian image uses mawk; interactive mode prevents FIFO input buffering.
# FIFO bytes exist only in kernel memory. The sole persistent output is the numeric whitelist.
(
  while :; do
    awk -W interactive -f /etc/nginx/waf-audit.awk < /tmp/verdant-waf-audit.fifo
  done
) &
