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
hover '{"text": "§9§lRARE DROP! §r§7(§r§f§r§9Enchanted Book (Smite VI)§r§7) §r§b(+100% ✯ Magic Find)"}'
hover '{"text": "§b§lRARE DROP! §r§7(§r§f§r§72x §r§f§r§9Foul Flesh§r§7) §r§b(+100% ✯ Magic Find)"}'
hover '{"text": "§6§lRARE REWARD! §r§bBob §r§efound a §r§6Recombobulator 3000 §r§ein their §r§5Obsidian Chest§r§e!"}'
hover '{"text": "§b[MVP§r§c+§r§b] Bob§r§f §r§eunlocked §r§5Necron’s Handle§r§e!"}'
hover '{"text": "    §r§dUndead Essence §r§8x12"}'
hover '{"text": "    §r§9Rejuvenate III"}'
hover '{"text": "§eYou received §r§a7x Enchanted Potato §r§efor killing a §r§6Locust§r§e!"}'
hover '{"text": "§6§lRARE DROP! §r§9Mutant Nether Wart §r§6(§r§6+1,344☘§r§6)"}'
hover '{"text": "§6§lRARE CROP! §r§aCropie §r§b(+120%)"}'
hover '{"text": "§a§lCAPTURE! §r§7You caught an §r§aEnt §r§7and gained §r§a3x Ent Shard§r§7!"}'
hover '{"text": "§r§d§lPRISTINE! §r§fYou found §r§a❤ Flawed Ruby Gemstone §r§8x4§r§f!"}'
hover '{"text": "    §r§9❤ Fine Ruby Gemstone §r§8x2"}'
hover '{"text": "§aYou found a §r§cScavenged Diamond Axe §r§awith your §r§cMetal Detector§r§a!"}'
hover '{"text": "§9§lRARE! §r§9Fire Talisman §r§egift with §r§b[MVP+] Bob§r§e!"}'
sleep 1
ls run/shots; W=$(xdotool search --onlyvisible --name Minecraft | tail -1); xdotool windowfocus "$W"; xdotool getwindowgeometry "$W"
xdotool mousemove 1000 300 click 1; sleep 1; xdotool key t; sleep 2
xdotool mousemove 1500 200; sleep 1; import -window root run/shots/00.png
xdotool getmouselocation; for r in $(seq 0 11); do
  y=$((1080 - 120 - 13 - r * 27)); xdotool mousemove 330 $y; sleep 0.8
  import -window root -crop 1300x900+0+180 +repage run/shots/r$(printf %02d $r).png
done
# x positions along the second newest lines, and a scroll check
xdotool mousemove 330 700; xdotool click 4; sleep 1; import -window root run/shots/zz-scroll.png
