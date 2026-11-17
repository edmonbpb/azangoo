#!/system/bin/sh
P=/data/data/com.azangoo.adhan/shared_prefs/com.azangoo.adhan_preferences.xml
sed -i 's|<string name="app_language">[^<]*</string>|<string name="app_language">en</string>|' $P
grep -o 'name="app_language">[^<]*' $P