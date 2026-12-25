mkdir -p run/shots
printf "tutorialStep:none\njoinedFirstServer:true\nrenderDistance:4\nguiScale:3\nonboardAccessibility:false\nskipMultiplayerWarning:true\nsoundCategory_master:0.0\npauseOnLostFocus:false\nchatWidth:1.0\n" > run/options.txt
MC=$(sed -n 's/^mc=//p' gradle.properties); ROOT=$PWD
M=$(curl -fsS https://piston-meta.mojang.com/mc/game/version_manifest_v2.json | jq -r --arg v "$MC" '.versions[]|select(.id==$v).url')
mkdir -p "$RUNNER_TEMP/server"; cd "$RUNNER_TEMP/server"
curl -fsS "$(curl -fsS "$M" | jq -r .downloads.server.url)" -o server.jar
echo eula=true > eula.txt
printf 'online-mode=false\nserver-ip=127.0.0.1\ngamemode=creative\ndifficulty=peaceful\nview-distance=4\nspawn-protection=0\nwhite-list=false\n' > server.properties
mkfifo in; (tail -f /dev/null > in &); (java -Xmx2G -jar server.jar nogui < in > server.log 2>&1 &)
for i in $(seq 60); do grep -q "Done (" server.log && break; sleep 3; done
cd "$ROOT"; say() { echo "$1" > "$RUNNER_TEMP/server/in"; sleep 0.3; }
export DISPLAY=:77; (Xvfb :77 -screen 0 1920x1080x24 >/dev/null 2>&1 &); sleep 2
(timeout 900 env -u CI ./gradlew runClient -Pselftest --no-daemon --args="--width 1920 --height 1080 --username CheeseBaron --quickPlayMultiplayer 127.0.0.1:25565" > run/out.txt 2>&1 &)
for i in $(seq 150); do grep -q "GALLERY ready=true" run/out.txt && break; sleep 4; done; sleep 15
hover() { echo "tellraw @a $1"; say "tellraw @a $1"; }
hover '{"text":"[MVP+] Bob: look at my sword","color":"aqua","hover_event":{"action":"show_text","value":"Click here to view Bobs profile\nSecond line"}}'
hover '["",{"text":"RARE DROP! ","color":"gold","bold":true},{"text":"Enchanted Diamond","color":"green"},{"text":" (+123% ✯ Magic Find)","color":"aqua"}]'
hover '{"text":"§6§lRARE DROP! §r§9Fel Pearl §r§b(+§r§b168% §r§b✯ Magic Find§r§b)"}'
hover '["",{"text":"PET DROP! ","color":"gold","bold":true},{"text":"Baby Yeti","color":"dark_purple"},{"text":" (+168% ✯ Magic Find)","color":"aqua"}]'
hover '["",{"text":"VERY RARE DROP! ","color":"dark_purple","bold":true},{"text":"(","color":"gray"},{"text":"◆ Couture Rune I","color":"gold"},{"text":")","color":"gray"},{"text":" (+168% ✯ Magic Find)","color":"aqua"}]'
hover '{"text":"You have angered a legendary creature... Lord Jawbus has arrived.","color":"red"}'
hover '["",{"text":"♔ TROPHY FISH! ","color":"gold","bold":true},{"text":"You caught ","color":"white"},{"text":"Lavahorse ","color":"blue"},{"text":"SILVER!","color":"gray","bold":true}]'
hover '["",{"text":"⛃ GOOD CATCH! ","color":"gold","bold":true},{"text":"You caught a ","color":"white"},{"text":"Enchanted Diamond","color":"green"},{"text":"!","color":"white"}]'
hover '["",{"text":"Party > ","color":"blue"},{"text":"[MVP+] Bob","color":"aqua"},{"text":": x: 10, y: 70, z: -20","color":"white"}]'
hover '["",{"text":"[Sacks] ","color":"gold"},{"text":"+128 items","color":"green","hover_event":{"action":"show_text","value":"Added items:\n +64 Wheat (Agronomy Sack)\n +64 Carrot (Agronomy Sack)"}},{"text":". (Last 30s.)","color":"gray"}]'
sleep 1
ls run/shots; W=$(xdotool search --onlyvisible --name Minecraft | tail -1); xdotool windowfocus "$W"; xdotool getwindowgeometry "$W"
xdotool mousemove 1000 300 click 1; sleep 1; xdotool key t; sleep 2
xdotool mousemove 1500 200; sleep 1; import -window root run/shots/00.png
xdotool getmouselocation; for r in $(seq 0 11); do
  y=$((1080 - 120 - 13 - r * 27)); xdotool mousemove 120 $y; xdotool mousemove $((r==0?60:330)) $y; sleep 0.8
  import -window root -crop 1300x900+0+180 +repage run/shots/r$(printf %02d $r).png
done
# x positions along the second newest lines, and a scroll check
xdotool mousemove 330 700; xdotool click 4; sleep 1; import -window root run/shots/zz-scroll.png
