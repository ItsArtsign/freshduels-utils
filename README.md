# freshduels-utils
A utility mod for FreshSMP Duels Server.

Stops you from attacking linked FreshSMP Duels team members while team protection is on.
Fabric, Minecraft 1.21.11 and 26.x.

- `G` toggles team protection, `=` opens the config.
- Accounts are verified with Mojang's session server, the same check a Minecraft server does on join.
  Your access token is never sent anywhere except Mojang.

## Building
```sh
./gradlew build
```
Jars are written to `versions/<minecraft version>/build/libs/`.
