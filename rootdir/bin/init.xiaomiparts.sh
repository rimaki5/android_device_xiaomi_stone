#!/vendor/bin/sh
#
# Copyright (C) 2026 The LineageOS Project
#
# SPDX-License-Identifier: Apache-2.0
#

ZRAM_DEV="/dev/block/zram0"
ZRAM_SYS="/sys/block/zram0"

if [ ! -e "$ZRAM_SYS/disksize" ]; then
    exit 0
fi

ENABLED=$(getprop persist.sys.kernel.zram_enabled)
SIZE_VAL=$(getprop persist.sys.kernel.zram_size)
ALGO=$(getprop persist.sys.kernel.zram_algo)

swapoff "$ZRAM_DEV" 2>/dev/null
echo 1 > "$ZRAM_SYS/reset" 2>/dev/null

if [ "$ENABLED" = "0" ]; then
    echo 0 > "$ZRAM_SYS/disksize" 2>/dev/null
else
    if [ -n "$ALGO" ] && [ -w "$ZRAM_SYS/comp_algorithm" ]; then
        echo "$ALGO" > "$ZRAM_SYS/comp_algorithm" 2>/dev/null
    fi
    if [ -n "$SIZE_VAL" ] && [ "$SIZE_VAL" -gt 0 ] 2>/dev/null; then
        if [ "$SIZE_VAL" -ge 1048576 ]; then
            BYTES=$(( (SIZE_VAL / 4096) * 4096 ))
        else
            BYTES=$(( SIZE_VAL * 1024 * 1024 ))
        fi
        echo "$BYTES" > "$ZRAM_SYS/disksize" 2>/dev/null
    fi
    mkswap "$ZRAM_DEV" 2>/dev/null
    swapon "$ZRAM_DEV" 2>/dev/null
fi
