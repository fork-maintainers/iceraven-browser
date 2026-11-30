#!/usr/bin/env bash

shopt -s globstar

cp automation/iceraven/assets/*.xml android-components/components/feature/search/src/main/assets/searchplugins
cp -f automation/iceraven/assets/list.json android-components/components/feature/search/src/main/assets/search

search_engines=( startpage brave )
for engine in "${search_engines[@]}"
do
  # Add the engine to GENERAL_SEARCH_ENGINE_IDS, right after GOOGLE_ID (not at a fixed line, which moves between versions).
  sed -i "/^internal val GENERAL_SEARCH_ENGINE_IDS =/,/^        GOOGLE_ID,\$/{/^        GOOGLE_ID,\$/a\        \"$engine\",
}" android-components/components/feature/search/src/main/java/mozilla/components/feature/search/storage/SearchEngineReader.kt
done

# sed -i "s#gleanPythonEnvDir#// gleanPythonEnvDir#g" android-components/**/*.gradle
sed -i "s#\.\./\.\./\.\./\.\./\.\./gradle/libs.versions.toml#../../../gradle/libs.versions.toml#g" android-components/**/*.gradle
sed -i "s#\.\./\.\./\.\./\.\./\.\./gradle/libs.versions.toml#../../../gradle/libs.versions.toml#g" android-components/**/*.kts

sed -i "s#, version.ref = \"python-envs-plugin\"##g" gradle/libs.versions.toml
sed -i "\#plugins {#a\    alias(libs.plugins.python.envs.plugin)" android-components/components/lib/integrity-googleplay/build.gradle

sed -i 's#mobile/android/version.txt#version.txt#g' android-components/plugins/config/src/main/java/ConfigPlugin.kt
sed -i 's#mobile/android/##g' android-components/components/lib/crash/build.gradle

git -C android-components apply < automation/iceraven/patches/top_sites_no_most_visted_sites.patch
git -C android-components apply < automation/iceraven/patches/toolbar.patch

python automation/iceraven/toolkit/crashreporter/generate_crash_reporter_sources.py

mkdir -p netwerk/dns
version=$(sed 's/\./_/g' version.txt)
tag=FIREFOX-ANDROID_${version}_RELEASE
wget https://raw.githubusercontent.com/mozilla-firefox/firefox/refs/tags/${tag}/netwerk/dns/effective_tld_names.dat -O netwerk/dns/effective_tld_names.dat