# freshduels-utils
A utility mod for FreshSMP Duels Server.

Stops you from attacking linked FreshSMP Duels team members while team protection is on.
Fabric, Minecraft 1.21.11 and 26.x.

- `G` toggles team protection, `=` opens the config, middle mouse pings a location for teammates on your server.
- `/tc <message>` sends a team chat message; `/tc` on its own toggles team chat mode.
- Toast notifications for pings and teammates joining or leaving your server (toggle them in the config).
- Teammates glow in their rank's color.
- Accounts are verified with Mojang's session server, the same check a Minecraft server does on join.
  Your access token is never sent anywhere except Mojang.

## Building
```sh
./gradlew build
```
Jars are written to `versions/<minecraft version>/build/libs/`.
