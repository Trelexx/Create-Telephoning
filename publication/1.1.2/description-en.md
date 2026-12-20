# Create: Telephoning

**Alpha 1.1.2 · Minecraft Java 1.21.1 · NeoForge · Java 21**

Put a rotary phone in the control room and a desk phone on the factory floor. Run a cable, power up the exchange and dial the extension. The phone across the factory will ring. When another player picks up, you can talk through Simple Voice Chat.

> **This mod is in alpha.** Expect bugs and possible compatibility changes. Back up your world before installing or updating.

## From two phones to a network of exchanges

- **Two ways to dial.** The office phone supports touch-tone dialing and redial. On the rotary phone, you can hear the pulses as the dial returns. Call history tracks incoming, outgoing and missed calls.
- **Four modules for the existing Create: Computer Energetics Server Rack.** The exchange assigns extensions and routes calls. The switch connects phones, the server stores the directory and the gateway links exchanges with different area codes.
- **Operator controls.** Use the exchange panel or a separate terminal to assign numbers, monitor active calls and manage routes to neighboring exchanges. The exchange owner and server operators can change settings.
- **Sound and status lights.** Switch to relay mode to hear mechanical clicks as calls connect, or use digital mode for electronic tones. LEDs indicate startup, readiness, activity and faults.
- **CC: Tweaked integration.** A running CEE computer can replace the telephone server. Run `telephoning` to export numbers and coordinates as a CSV file to the computer’s disk or a mounted memory module.

## Installation

Use [NeoForge](https://neoforged.net/) 21.1.268. Place `create_telephoning-1.1.2.jar` and the four required mods in your `mods` folder. For multiplayer, install them on the server and every player's client. Download dependencies separately.

| Required mod | Tested version for 1.21.1 |
| --- | --- |
| [Create](https://modrinth.com/mod/create/) | 6.0.10 |
| [Create: Electro Energetics](https://modrinth.com/mod/create-electro-energetics/version/ZMfRgLy5) | Exactly 1.21.1-1.1.4 |
| [CC: Tweaked](https://modrinth.com/mod/cc-tweaked) | 1.122.0, the `forge` build |
| [Create: Computer Energetics](https://discord.gg/dfxk5T2Bry) by newclear | Exactly 1.0.43, file `computercraft_cee_addon-1.0.0+86f9ab3.jar` |

**For voice calls**, install [Simple Voice Chat](https://modrinth.com/mod/simple-voice-chat) 2.6.28 on the server and both callers’ clients. Follow the [server setup guide](https://modrepo.de/minecraft/voicechat/wiki/server_setup). Without voice chat, you can still dial, hear phones ring and answer calls. Telephoning stores call details but does not record conversations to disk.

**For recipes**, install [JEI](https://modrinth.com/mod/jei) 19.76.1.484 and [MezzConfig](https://modrinth.com/mod/7tEfOcA7) 0.7.5 standalone. Search for `@create_telephoning` in JEI.

## Your first call

1. Hold the exchange module and right-click an empty slot on the front of a Create: Computer Energetics Server Rack. Repeat with the telephone server and switch.
2. Supply 120 V to the modules in the CEE simulation or turn on a connected rack power supply. Phones draw power from the line.
3. Use Create: Computer Energetics data cables to connect the gold DATA ports as shown below. Modules in the same rack still need data cables.

```text
Server ── Exchange ── Switch ── Office phone
                        └────── Rotary phone
```

4. Right-click each phone with an empty hand to check its number. If the second phone shows `400-102`, dial `102` from the same exchange. Press Call or Enter. On a rotary phone, let the dial return after each digit. The call starts automatically about 2.2 seconds after the last digit.
5. The other player opens the ringing phone and accepts the call. Keep both phone screens open and stay within six blocks of your phone while talking.

**To call another exchange**, connect both exchanges to separate ports on a powered gateway and allow the route at both ends. Dial `401101` to reach `401-101`.

## Alpha notes and troubleshooting

- **Do I need a Data Hub or Memory Module?** The telephone server stores its own directory. Power it and connect it to the exchange with a DATA cable. A memory module is useful for CSV exports from a computer.
- **No service?** Check power, the server and cabling. Solid green means ready, flashing green means activity, yellow means startup or standby and red indicates a fault. An unpowered module goes dark.
- **Can I call through a portal?** The entire route must stay in loaded chunks in the same dimension. The mod does not keep chunks loaded.
- **Will I lose my numbers?** Registrations survive power cuts. Removing or breaking the exchange clears its registrations. Breaking a phone releases its number.
- **Where are the settings?** Edit `create_telephoning-server.toml` to change numbering, call limits and volume or disable individual sounds. Check `config` and your world's `serverconfig` folder.

When reporting a bug, include mod versions, steps to reproduce it and a screenshot of the wiring. For startup failures, include the relevant error from `logs/latest.log`.
