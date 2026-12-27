# Polychat3

Polychat3 joins the chat of several Minecraft servers with each other and with a Discord channel. It also gives staff one set of bans, mutes, warns and whitelisted players for all of them.

It has two parts. The hub is a small server that runs on its own. The mod goes on each game server and keeps one connection open to the hub.

Heather White and Edward Pratt make it for ModdedMinecraftClub, as the successor to polychat2. There is no release yet, and the protocol may still change.

- [What it does](#what-it-does)
- [Set up the hub](#set-up-the-hub)
- [Set up a game server](#set-up-a-game-server)
- [Set up Discord](#set-up-discord)
- [Commands](#commands)
- [Scheduled restarts and broadcasts](#scheduled-restarts-and-broadcasts)
- [Connect servers on other machines](#connect-servers-on-other-machines)
- [Build and test](#build-and-test)
- [Credits](#credits)

## What it does

**Chat**

- Chat, joins and leaves on one game server show on all the others and in Discord, tagged with the server's id: `[A5] Steve: hi`.
- What people type in the Discord channel shows in game.
- A game server that loses its connection gets what it missed when it is back, up to the last 200 lines.

**Moderation**

- A ban, a mute or a whitelist change reaches every game server. One that is off catches up when it starts.
- Bans and mutes made in Discord can end by themselves, for example after `7d`.
- A warn is shown to the player in game, at once or when they next join, and staff can look it up later.

**Running the servers**

- Game servers restart at set times, with a countdown for the players on that server.
- Discord shows which servers are up and who is on them, in a message that stays current.
- People apply to join a server through a form in Discord. Staff approve or reject with a button.
- Broadcasts go to every game server, one every few minutes.

## Set up the hub

The hub needs Java 8 or newer. There are no downloads yet, so [build](#build-and-test) `polychat3-server-0.1.jar` first.

1. Start it once in a folder of its own. It writes `config/polychat-server.jsonc` and stops.

   ```sh
   java -jar polychat3-server-0.1.jar
   ```

2. Set `server_token` in that file to a long random text. Every game server connects with this same token.
3. List the modules you want in `modules`, for example `["broadcasts", "discord", "restarts"]`.
4. Start it again. Each module but `console` writes its own file in `config` the first time. Fill those in and start the hub once more. It won't run with `discord` on until [that file](#set-up-discord) is filled in.

| Key | Default | Meaning |
|---|---|---|
| `server_token` | none | The token every game server connects with. Keep it secret. |
| `bind_address` | `127.0.0.1` | The address the hub listens on. The default only lets this machine connect. |
| `server_port` | `5005` | The port the hub listens on. |
| `modules` | `[]` | The modules to switch on, in order. |
| `command_timeout_s` | `10` | How many seconds a game server has to answer a command. |

| Module | What it does |
|---|---|
| `discord` | The Discord bot: chat, commands, the server list and applications. |
| `restarts` | Restarts game servers on a schedule. |
| `broadcasts` | Sends messages to every game server in turn. |
| `console` | Takes commands typed into the hub's console. |

The comments in each file say what its keys do. After a change, run `/reload` in Discord or type `reload` in the console. A file with a mistake is refused, and the settings in use stay. `polychat-server.jsonc` and a few Discord settings are only read when the hub starts.

The hub keeps its lists in the same folder: `polychat-bans.json`, `polychat-mutes.json`, `polychat-warns.json`, `polychat-whitelist.json` and `discord-applications.json`. Back these up.

## Set up a game server

| Loader | Minecraft |
|---|---|
| Forge | 1.7.10, 1.12.2, 1.16.5, 1.18.2, 1.19, 1.19.2, 1.20.1 |
| Fabric | 1.18.2 |
| NeoForge | 1.21 |

The mod has run on all of these.

1. Put the jar for your loader and version in `mods`. On Fabric, add Fabric API too. Players don't need the mod.
2. Start the server once. It writes `config/polychat-client.jsonc` and stops.
3. Fill in the file. `serverId` must be different on every server, and `token` is the hub's `server_token`.
4. Start the server again. When it is connected, the hub logs a line such as `a5 (All the Mods 5) connected from ...`.

| Key | Meaning |
|---|---|
| `serverId` | 1 to 16 lowercase letters, digits, `_` or `-`, for example `a5`. Shown in capitals as the tag. |
| `name`, `address`, `maxPlayers` | What Discord shows for this server. |
| `colour` | The colour of this server's tag on the other servers. |
| `serverAddress`, `serverPort` | Where the hub listens. |
| `serverTls` | `true` when the hub is behind a proxy that handles TLS. |
| `token` | The hub's `server_token`. |
| `commands` | This server's own version of a command the hub runs, see below. |

The hub runs ordinary console commands, and some differ between servers. `commands` replaces them by name, and `$args` stands for what the hub fills in:

```jsonc
"commands": {
    "tps": "neoforge tps $args",
    "promote": "ftbranks add $args vip"
}
```

`tps` is `forge tps` unless you change it, so NeoForge and Fabric servers need their own.

## Set up Discord

Fill in `config/discord.jsonc`. These are the keys to start with:

| Key | Meaning |
|---|---|
| `bot_token` | The bot's token. Keep it secret. |
| `chat_channel_id` | The channel where game chat and Discord meet. |
| `admin_role_ids` | The roles that may use every command. While it is empty, nobody may use the admin ones. |
| `moderator_role_ids` | The roles that may mute, ban and warn. |
| `game_moderation` | Set `enabled` to `true` for the ban and warn commands. |
| `info_channel_id` | A channel for the server list, which nothing else is posted in. Leave it empty for none. |
| `info_servers` | The servers in that list, in order, for example `[{"id": "a5"}]`. Only the ones named here show. |
| `applications` | Applications to join a server, off by default. |

To copy an id, switch on Developer Mode in Discord under Settings, Advanced, then right-click the channel or role.

The bot pings nobody, except an applicant when it tells them the result.

### Applications

The bot keeps a message with an Apply button in one channel. The button opens a form for a Minecraft name, a server and a screenshot. Staff see each application in their own channel and approve or reject it there.

An approved applicant gets that server's Discord role. The hub also runs `promote_command` on the game server, at once or when it next starts.

The bot needs Manage Roles, a role of its own above every role it gives, and Attach Files, Embed Links and Read Message History in the staff channel.

## Commands

### In Discord

| Command | Who | What it does |
|---|---|---|
| `/online` | everyone | Lists the servers and who is on them. |
| `/tps <server>` | everyone | Shows how well a server keeps up. |
| `/mute <player> [duration]`, `/unmute <player>` | moderators | Stops or allows a player's chat. |
| `/ban <player> <reason> [duration]`, `/unban <player>` | moderators | Bans or unbans a player. |
| `/bans` | moderators | Lists who is banned, why and until when. |
| `/warn <player> <reason>` | moderators | Warns a player, who is told in game. |
| `/warnings <player>` | moderators | Lists the warns a player was given. |
| `/whitelist add <players>`, `/whitelist remove <players>` | admins | Changes the whitelist for up to 50 players at once. |
| `/whitelist list` | admins | Lists who is on the whitelist. |
| `/restart <server>` | admins | Stops a server, so its start script brings it back. |
| `/exec <server or all> <command>` | admins | Runs a console command and shows the answer. |
| `/reload` | admins | Reads the config files again. |

- **Duration** is a number and `m`, `h`, `d` or `w`: `30m`, `12h`, `7d`, `2w`. Leave it out for a ban or mute that stays until someone lifts it. The hub lifts it within 30 seconds of its end. To change a duration, lift the ban or mute and set it again.
- **`/mute`** finds players by name while they are online. For someone offline, use their UUID.
- **`/whitelist`** never switches a server's own whitelist on or off. Names you added on one server by hand stay there.

### In game

| Command | Who | What it does |
|---|---|---|
| `/polychat silence` | players | Hides other servers and Discord for yourself, until you run it again. Broadcasts still show. |
| `/polychat mute <player>`, `/polychat unmute <player>` | operators | Stops or allows the chat of a player on this server, everywhere. |
| `/polychat ban <player> <reason>`, `/polychat unban <player>` | operators | Bans or unbans a player everywhere, with no end. |
| `/polychat warn <player> <reason>` | operators | Warns a player. |

Operators are level 2 and up. The server's console may use these too, except `silence`.

### In the hub's console

With the `console` module on:

- `run <server> <command> [arguments]` runs a console command on one game server.
- `reload` reads the config files again.

## Scheduled restarts and broadcasts

The `restarts` module stops a server after a countdown. It doesn't start it again: the game server needs a start script that runs it in a loop.

Give each server in `config/restarts.jsonc` one of these:

```jsonc
"warnings_s": [300, 60, 30, 10],
"servers": [
    // At these times, in the time zone of the hub's machine
    { "id": "gtnh", "at": ["02:00", "10:00", "18:00"] },
    // 12 hours after each start
    { "id": "a5", "every_hours": 12 }
]
```

Use `at` when two servers must not restart together. `every_hours` drifts, because it counts from each start.

The `broadcasts` module sends the `messages` in `config/broadcasts.jsonc` in turn, one every `interval_minutes`. Write addresses with `https://` in front, so players can click them.

## Connect servers on other machines

**Never open the hub's port to the public internet.** The connection is not encrypted, so the token can be read on the way. Anyone who has the token can pose as a game server, and the hub can run any console command on the real ones.

On a private network, set `bind_address` to the hub's own address there. `0.0.0.0` listens on every address, so only use it on a machine the internet can't reach.

Over any other network, put a proxy that handles TLS in front of the hub, such as Caddy or nginx:

1. Leave `bind_address` at `127.0.0.1`, so only the proxy reaches the hub.
2. Give the hub a hostname of its own, and have the proxy pass `wss` on it to `127.0.0.1:5005`. Allow WebSocket messages up to 1 MiB.
3. On each game server, set `serverTls` to `true`, `serverAddress` to that hostname and `serverPort` to the proxy's port.

The mod refuses a certificate that is not valid for the hostname. If a Java 8 server logs a certificate error for a good one, update its Java: old builds don't know newer authorities such as Let's Encrypt.

## Build and test

Gradle builds everything with Java 8.

```sh
./gradlew :core:build :server:build    # the hub, with its tests
./gradlew :client:build                # the mod, one jar for each version
```

The hub's jar is in `server/build/libs`, the mod's jars are in `client/build/libs`.

Run `:client:build` on its own. It uses Go!Agnostic to make a jar for each loader and version.

| When | Add |
|---|---|
| You want the latest Go!Agnostic | `--refresh-dependencies` |
| A second build with nothing changed fails at `GoAgnosticFinalise` | `--rerun-tasks` |
| `maven.heather.computer` is down, which stops every Gradle command | `--offline` |

### Try it without Minecraft

`fakeclient` acts as a game server with one player, Tester. It prints what the hub sends, and sends each line you type as chat. `/stop` ends it.

```sh
./gradlew :fakeclient:shadowJar
POLYCHAT_TOKEN=... java -jar fakeclient/build/libs/polychat3-fakeclient-0.1.jar --id fa --name "Fake A"
```

Add `--url wss://host:port` for a hub that is not on `ws://localhost:5005`.

### Find your way around

| Folder | What is in it |
|---|---|
| `core` | The protocol, and the mod's side of the connection. |
| `server` | The hub and its modules. |
| `client` | The mod. |
| `fakeclient` | The stand-in for a game server. |

[PROTOCOL.md](PROTOCOL.md) describes every message between the mod and the hub.

## Credits

Polychat3 is built on these:

- [Go!Agnostic](https://github.com/HeatherComputer/Go-Agnostic) by Heather White turns one mod into a jar for each loader and Minecraft version.
- [JDA](https://github.com/discord-jda/JDA) runs the Discord bot.
- [Java-WebSocket](https://github.com/TooTallNate/Java-WebSocket) carries the connection between the mod and the hub.
- [Gson](https://github.com/google/gson) reads and writes the messages and the config files.
