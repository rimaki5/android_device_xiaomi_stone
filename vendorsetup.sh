# Clone extra repos if missing
smart_clone() {
    local url=$1; local path=$2; local branch=$3
    if [ ! -d "$path" ]; then
        if [ -n "$branch" ]; then git clone "$url" -b "$branch" "$path"; else git clone "$url" "$path"; fi
    fi
}
smart_clone https://github.com/rimaki5/android_hardware_dolby hardware/dolby sony-A17
smart_clone https://github.com/LineageOS/android_hardware_xiaomi hardware/xiaomi lineage-24.0
smart_clone https://github.com/rimaki5/android_kernel_xiaomi_stone kernel/xiaomi/stone meme && cd kernel/xiaomi/stone && curl -LSs "https://raw.githubusercontent.com/Baka-SU/BakaSU/main/kernel/setup.sh" | bash && cd -
smart_clone https://github.com/rimaki5/android_vendor_xiaomi_stone vendor/xiaomi/stone lineage-24.0
smart_clone https://github.com/rimaki5/android_packages_apps_DolbyUI packages/apps/DolbyUI
