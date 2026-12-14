"""Prepare an isolated, redistributable build without Discord or contact locks."""
from pathlib import Path
import json
import shutil

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'build' / 'standalone'
VERSION = '1.25.6-standalone'
OUT.mkdir(parents=True, exist_ok=True)

for name in ('gradlew', 'gradlew.bat', 'settings.gradle'):
    shutil.copy2(ROOT / name, OUT / name)
shutil.copytree(ROOT / 'gradle', OUT / 'gradle', dirs_exist_ok=True)
shutil.copytree(ROOT / 'src/main', OUT / 'src/main', dirs_exist_ok=True)
shutil.copytree(ROOT / 'src/test', OUT / 'src/test', dirs_exist_ok=True)
properties = (ROOT / 'gradle.properties').read_text(encoding='utf-8')
properties = properties.replace('version=1.25.5', 'version=' + VERSION)
(OUT / 'gradle.properties').write_text(properties, encoding='utf-8')
build = (ROOT / 'build.gradle').read_text(encoding='utf-8').split('// Testes dentro do jogo:')[0]
build += '''
fabricApi {
    configureTests {
        createSourceSet = true
        modId = "avisaareia-gametest"
        enableGameTests = false
        enableClientGameTests = true
        eula = true
    }
}
tasks.named('runClientGameTest') {
    jvmArgs '-Dfabric.client.gametest.disableNetworkSynchronizer=true'
}
'''
(OUT / 'build.gradle').write_text(build, encoding='utf-8')

main = OUT / 'src/main/java/avisaareia'
for name in ('DiscordControl', 'DiscordProtocol', 'AttentionGuard', 'AttentionSignals', 'RejoinFlow', 'RejoinSettings'):
    (main / (name + '.java')).unlink(missing_ok=True)
(main / 'mixin/AttentionPositionMixin.java').unlink(missing_ok=True)

p = main / 'AvisaAreia.java'
text = p.read_text(encoding='utf-8')
begin = text.index('\tprivate static final DiscordControl DISCORD')
end = text.index('\n\tpublic static AutoMiner autoMiner()', begin)
text = text[:begin] + text[end:]
text = text.replace('\tprivate static boolean discordEnabled;\n', '')
text = text.replace(' || REJOIN.isActive()', '')
text = text.replace('\t\tREJOIN.onMessage(message);\n', '')
text = text.replace('\t\tATTENTION.load();\n', '')
text = text.replace('\t\tDISCORD.start(discordEnabled);\n', '')
text = text.replace(' WATCHDOG.capture(client, windowsNotifications, stalledSeconds, notificationSound); DISCORD.capture(client);',
                    ' WATCHDOG.capture(client, windowsNotifications, stalledSeconds, notificationSound);')
text = '\n'.join(line for line in text.split('\n') if 'client -> DISCORD.close()' not in line)
text = text.replace('if (!overlay) ATTENTION.onChat(message, false, true); ', '')
begin = text.index('\t\tClientReceiveMessageEvents.CHAT.register(')
end = text.index('\n\t\tScreenEvents.AFTER_INIT.register(', begin)
text = text[:begin] + text[end:]
text = '\n'.join(line for line in text.split('\n') if not any(token in line for token in (
    'if (REJOIN.isActive())', 'if (ATTENTION.isPaused()', 'ATTENTION.tick(client);',
    'REJOIN.tick(client);', 'REJOIN.cancel(', 'discordEnabled = ', '"discordHabilitado"')))
assert not any(word in text for word in ('DISCORD', 'ATTENTION', 'REJOIN', 'DiscordControl', 'AttentionGuard'))
p.write_text(text, encoding='utf-8')
for name in ('AutoMiner', 'AutoSaque', 'RaidLoop'):
    p = main / (name + '.java')
    text = p.read_text(encoding='utf-8').replace('\t\tif (!AvisaAreia.automationAllowed()) return;\n', '')
    p.write_text(text, encoding='utf-8')
p = main / 'AutomationWatchdog.java'
text = p.read_text(encoding='utf-8').replace('\t\t\tAvisaAreia.discord().notice(title, message);\n', '')
p.write_text(text, encoding='utf-8')

p = OUT / 'src/main/resources/avisaareia.mixins.json'
mixins = json.loads(p.read_text(encoding='utf-8'))
mixins['client'].remove('AttentionPositionMixin')
p.write_text(json.dumps(mixins, indent=2) + '\n', encoding='utf-8')
p = OUT / 'src/main/resources/fabric.mod.json'
meta = json.loads(p.read_text(encoding='utf-8'))
meta['name'] = 'SaqueAuto - Independente'
meta['description'] = 'Saque automatico e Avisa Areia. Controle local por H e /saqueauto; sem Discord, login externo ou pausa por contato.'
p.write_text(json.dumps(meta, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')

tests = OUT / 'src/test/java/avisaareia'
for name in ('AttentionSignalsTest', 'DiscordProtocolTest'):
    (tests / (name + '.java')).unlink(missing_ok=True)
p = tests / 'RaidIslandTest.java'
text = p.read_text(encoding='utf-8')
begin = text.index('\t@Test void pantanalRaidReportIsNotMistakenForContact()')
end = text.index('\t@Test void recognizesPantanalSignalsAndRejectsBadIslandRequests()', begin)
text = text[:begin] + text[end:]
begin = text.index('\n\t\tlong now = 1000;')
text = text[:begin] + '\n\t}\n}\n'
text = text.replace('recognizesPantanalSignalsAndRejectsBadIslandRequests', 'recognizesPantanalSignals')
p.write_text(text, encoding='utf-8')

gametest = OUT / 'src/gametest/java/avisaareia'
gametest.mkdir(parents=True, exist_ok=True)
for source in (ROOT / 'src/standaloneTest').glob('*.java'):
    shutil.copy2(source, gametest / source.name)
resources = OUT / 'src/gametest/resources'
resources.mkdir(parents=True, exist_ok=True)
(resources / 'fabric.mod.json').write_text(json.dumps({
    'schemaVersion': 1, 'id': 'avisaareia-gametest', 'version': '1.0.0', 'environment': 'client',
    'entrypoints': {'fabric-client-gametest': ['avisaareia.StandaloneClientTest'],
                    'preLaunch': ['avisaareia.StandaloneFixture']},
    'depends': {'avisaareia': '*'},
}, indent=2), encoding='utf-8')
run = OUT / 'build/run/clientGameTest/avisa-areia'
run.mkdir(parents=True, exist_ok=True)
(run / 'attention.json').write_text(json.dumps({'paused': True, 'reason': 'Old installation lock',
    'message': 'Historical state must not block standalone', 'mode': 'saque', 'at': 1}), encoding='utf-8')

for p in (OUT / 'src/main').rglob('*'):
    if p.suffix in ('.java', '.json'):
        text = p.read_text(encoding='utf-8')
        assert not any(token in text for token in ('AvisaAreiaDiscord', 'discord()', 'DiscordControl',
            'ATTENTION', 'REJOIN', 'automationAllowed', '/controle retomar')), p
print(json.dumps({'project': str(OUT), 'version': VERSION}))
