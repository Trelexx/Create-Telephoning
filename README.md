# Create: Telephoning

**1.2.0 Alpha** · Minecraft Java 1.21.1 · NeoForge 21.1.268 · Java 21

[Русская документация](README.ru.md) · [Release notes](docs/changes-1.2.0.txt) · [Test results](docs/checks-1.2.0.log)

Build a wired telephone network between workshops, factories and towns. Dial an extension on a desk or rotary phone, route calls between exchanges and leave voice messages when nobody picks up.

![Telephone workshop in Minecraft](docs/workshop.png)

## First call

1. Fit an exchange, a telephone server and a switch in the Create: Computer Energetics server rack. Supply 120 V in the CEE simulation or power the rack with its PSU.
2. Connect the server to the exchange, the exchange to the switch and both phones to the switch using DATA cables.
3. Right-click each phone to check its number. Dial the other extension and press Call. On the rotary phone, let the dial return between digits.
4. Keep both phone screens open during a call. To connect two exchanges, link them through a powered gateway and allow the route at both ends.

## Voicemail

Open Mail on a phone you placed. Choose a delay of 5, 10 or 20 seconds and optionally record a greeting. Each phone holds five messages of up to 20 seconds each. Saved messages and greetings are stored unencrypted in server world data. Breaking the phone clears its mailbox. Live calls are not recorded.

## Installation and development

Back up your world before updating. Install matching client and server versions. Required dependencies are Create 6.0.10, Create: Electro Energetics 1.21.1-1.1.4, CC: Tweaked 1.122.0 and [Create: Computer Energetics](https://discord.gg/dfxk5T2Bry) (standard file `computercraft_cee_addon-1.0.0+86f9ab3.jar`, internal version 1.0.43). Install only one copy of this dependency. Simple Voice Chat 2.6.28 enables speech and voicemail. JEI and MezzConfig are optional.

For development, put the seven JARs listed in [dependencies.sha256](dependencies.sha256) in the local libs directory. Run the following commands with JDK 21.

    ./gradlew clean build
    ./gradlew -PtestNetwork runGameTestServer

The mod JAR is written to build/libs. See the [architecture notes](docs/architecture.md) and [test guide](docs/tests.md) for integration details.

## License

[All Rights Reserved](LICENSE). Third-party licenses remain in effect.
