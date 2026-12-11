# ModSecurity native H records arrive over a FIFO. Emit only numeric rule IDs.
# Never print the input record, matched data, request headers, URLs or transaction IDs.
{ sub(/\r$/, "") }
/^-+[A-Za-z0-9]+-+H--$/ { in_h = 1; next }
/^-+[A-Za-z0-9]+-+[A-Z]--$/ { in_h = 0; next }
in_h && /^(Message: |ModSecurity: )/ {
    value = substr($0, 1, 4096)
    # Rule metadata precedes msg/data. Exclude attacker-controlled matched-data text.
    sub(/ \[msg .*/, "", value)
    sub(/ \[data .*/, "", value)
    if (match(value, /\[id "[0-9]+"\]/)) {
        rule = substr(value, RSTART + 5, RLENGTH - 7)
        if (length(rule) >= 3 && length(rule) <= 9) {
            printf "{\"event\":\"waf.rule\",\"ruleId\":%s}\n", rule
            fflush()
        }
    }
}
