mkdir -p run/shots
printf "tutorialStep:none\njoinedFirstServer:true\nrenderDistance:10\nguiScale:3\nonboardAccessibility:false\nskipMultiplayerWarning:true\nsoundCategory_master:0.0\npauseOnLostFocus:false\nchatWidth:1.0\n" > run/options.txt
MC=$(sed -n 's/^mc=//p' gradle.properties); ROOT=$PWD
M=$(curl -fsS https://piston-meta.mojang.com/mc/game/version_manifest_v2.json | jq -r --arg v "$MC" '.versions[]|select(.id==$v).url')
S="$RUNNER_TEMP/server"; mkdir -p "$S"; cd "$S"
curl -fsS "$(curl -fsS "$M" | jq -r .downloads.server.url)" -o server.jar
echo eula=true > eula.txt
printf 'online-mode=false\nserver-ip=127.0.0.1\ngamemode=creative\ndifficulty=peaceful\nlevel-seed=2151901553968352745\nview-distance=10\nspawn-protection=0\nwhite-list=false\nenforce-whitelist=false\nallow-flight=true\n' > server.properties
mkfifo in; (tail -f /dev/null > in &); (java -Xmx2G -jar server.jar nogui < in > server.log 2>&1 &)
for i in $(seq 60); do grep -q "Done (" server.log && break; sleep 3; done
say() { echo "$1" > "$S/in"; sleep 0.5; }
say "gamerule send_command_feedback false"; say "gamerule sendCommandFeedback false"; say "gamerule log_admin_commands false"; say "gamerule logAdminCommands false"
cd "$ROOT"
export DISPLAY=:77; (Xvfb :77 -screen 0 1920x1080x24 >/dev/null 2>&1 &); sleep 2
for scale in 3 4; do
sed -i "s/^guiScale:.*/guiScale:$scale/" run/options.txt
JAVA_TOOL_OPTIONS="-Dsbrat.gallery=scale$scale" timeout 700 env -u CI ./gradlew runClient -Pselftest --no-daemon --args="--width 1920 --height 1080 --username CheeseBaron --quickPlayMultiplayer 127.0.0.1:25565" 2>&1 | grep -E "GALLERY|No skin|ERROR|Exception|at com|Caused|FAILED" | cut -c1-300 | tail -100
done
