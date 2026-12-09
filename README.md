# Thorium for Minestom

Minestom port of the [Thorium](https://thorium.ac) server plugin. It streams the packets your
server already handles to the Thorium engine and applies the verdicts that come back.

Targets Minestom `2026.12.08a-26.4` (Minecraft 26.4), Java 25.

## Install

Served by [JitPack](https://jitpack.io/#ThoriumAC/Thorium-Minestom-Plugin); no login needed. The
version is the git tag, which carries the Minecraft version it was built for (`1.2.0-26.4`,
`1.1.0-1.21.11`); use the one matching your Minestom.

```kotlin
repositories {
    mavenCentral()
    maven("https://jitpack.io")
}

dependencies {
    implementation("net.minestom:minestom:2026.12.08a-26.4")
    implementation("com.github.ThoriumAC:Thorium-Minestom-Plugin:1.2.0-26.4")
}
```


## Use

```java
MinecraftServer server = MinecraftServer.init(new Auth.Online());
// ... instances, your own listeners ...
ThoriumMinestom thorium = ThoriumMinestom.start(Path.of("thorium"))   // data folder, for captures
        .permissions((player, node) -> myPerms.has(player, node));       // optional, see below
server.start("0.0.0.0", 25565);
```

**Order matters.** Call `ThoriumMinestom.start()` before the server registers its own chat listeners.
The mute listener sits directly on `MinecraftServer.getGlobalEventHandler()` (a node's own listeners run
before its child nodes, so only that beats your listeners); a chat listener added to the global handler
before `start()` would run first and see a muted player's message. The chat log, in contrast, is its own
child node with priority `Integer.MAX_VALUE`, so it runs after every child node; listeners added directly to
the global handler after Thorium cannot be observed by it.

The first start writes `config/thorium.properties` (an old `<data folder>/thorium.properties` is
moved there). Run `/thorium setup <code>` with a code from the dashboard, or set `server-token` and
`server-name` by hand and run `/thorium reconnect`.

## Privacy

Thorium sends the packets and server events it needs for detection. As of 1.2.0 it also sends
**chat messages**, and the network stores them (120 days) unless the owner turns "Store chat" off on
the dashboard; nothing is sent while it is off. Commands and books are never sent. A muted
player's blocked message is stored too, flagged as not shown.

## Moderation

Staff commands, handled by the Thorium engine so they work across every server on the network and
show on the dashboard and in the Discord bot:

| Command | What it does |
|---|---|
| `/ban <player> [reason]` | permanent ban |
| `/tempban <player> <duration> [reason]` | ban that expires (`30m`, `1d2h`, `1w`) |
| `/unban <player> [reason]` | lift a ban |
| `/mute <player> [duration] [reason]` | block chat, permanent without a duration |
| `/unmute <player> [reason]` | lift a mute |
| `/warn <player> <reason>` | title and chat warning; shown on next join if offline |
| `/kick <player> [reason]` | kick |
| `/history <player> [page]` | every ban, mute, warning and kick on record |

Every command also exists with a `t` prefix (`/tban`, `/tmute`, `/thistory`, ...). Set
`commands.take-over=never` in `config/thorium.properties` to register only those. The console may
always use them. If Thorium is not connected, commands answer "Thorium is offline"; if the engine
does not reply within 10 seconds, "Thorium did not respond".

### Permissions

Minestom has no permission system, so Thorium asks the predicate you pass to `.permissions(...)`.
Without one, a player needs permission level 2 or higher for the moderation nodes.

| Node | Grants |
|---|---|
| `thorium.ban` `thorium.tempban` `thorium.unban` `thorium.mute` `thorium.unmute` `thorium.warn` `thorium.kick` `thorium.history` | the matching command |
| `thorium.moderator` | all of the above |
| `thorium.mute.exempt` | chatting while muted |
| `thorium.report`, `thorium.alerts`, `thorium.admin` | as before |

### Messages and punish commands

`messages.mute`, `messages.tempban` and `messages.warn` set the texts shown to players (the
network's dashboard settings override them). Placeholders: `%player% %reason% %issuer% %duration%
%expires%`.

Minestom has no ban list. Two separate settings run console commands:

- `punish-commands.<action>` (`ban`, `tempban`, `unban`, `mute`, `tempmute`, `unmute`, `warn`, `kick`) run
  **only** for staff actions Thorium pushes to this server, to record them in your own system. Placeholders:
  `%player% %uuid% %reason% %issuer% %duration%` (like `2h30m`) and `%duration_seconds%`. A timed ban uses
  `tempban`, a timed mute uses `tempmute` (without one it is not pushed). `%player%` must be a valid username
  (`[A-Za-z0-9_]{1,16}`) or the command is skipped with a warning; `%reason%` and `%issuer%` have section
  signs and control characters removed, whitespace collapsed and a leading `-` replaced with U+2010, so they
  cannot inject flags.
- `ban-command` and `unban-command` apply to **automatic** (anti-cheat) permanent bans. They are not aliases
  of the `punish-commands` keys, and an expiring ban never runs `ban-command` (it kicks with the tempban
  message, or runs `punish-commands.tempban` when pushed).

`mute-blocked-commands` (default `msg,tell,w,whisper,me,r,reply,m,pm,dm`) lists commands a muted player
cannot run; `thorium.mute.exempt` bypasses it. `ThoriumPunishedEvent` fires only when something was applied
on this server, and `ThoriumPunishEvent`/`ThoriumPunishedEvent` fire once per punishment.

## Developer API

`ac.thorium.mc.api` is the stable surface (it is not relocated). Use it to apply punishments from
your own code, or to import ones your own ban system already applied:

```java
ThoriumApi api = thorium.api();                    // never null
api.isMuted(uuid);  api.muteExpiry(uuid);          // OptionalLong, 0 = permanent
api.punish(PunishRequest.of(Action.TEMPBAN, uuid, 3_600_000, "fly", "MyPlugin"))
   .thenAccept(result -> log(result.ok(), result.lines()));
api.record(Action.BAN, uuid, "Steve", "cheating", "Alex", 0, "MyBans", "ban-1234"); // already applied: record only
api.history(uuid).thenAccept(entries -> ...);
```

Minestom events (on the global event handler): `ThoriumPunishEvent` (cancellable, before a
punishment is applied here), `ThoriumPunishedEvent` (after), and `ThoriumChatLogEvent`
(cancellable; `setMessage` redacts) before a chat line is queued for storage.
