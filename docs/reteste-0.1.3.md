# TabCapture Lab 0.1.3 • reteste no Galaxy Tab S10+

## Atualização via ADB

Baixe o APK e o arquivo de verificação na [prévia 0.1.3](https://github.com/brenopoubel0324/TabCapture-Lab/releases/tag/0.1.3). O pacote continua sendo lab.tab.capture e o código da versão é 4. Com um único Tab autorizado, no mesmo perfil Android, confira o arquivo e a assinatura antes de instalar. Interrompa se qualquer verificação falhar.

```bash
set -euo pipefail
apk=TabCapture-Lab-0.1.3.apk
sha256sum -c TabCapture-Lab-0.1.3.sha256
apksigner verify --print-certs "$apk" | grep -F 'certificate SHA-256 digest: edfc61e0e20e29d0ea8c7396b596a8045b38e058274ab615908dd22e3d56deb2'
adb shell getprop ro.product.model
```

Depois de confirmar o Tab correto, atualize sem desinstalar, sem limpar dados e sem forçar downgrade.

```bash
adb install -r TabCapture-Lab-0.1.3.apk
adb shell dumpsys package lab.tab.capture | grep -E 'versionCode=|versionName='
```

Confirme 0.1.3 e o histórico. Se o provedor compatível com Shizuku estiver parado, inicie-o via ADB, sem root. Deixe a pessoa operando o Tab confirmar permissões e consentimento. Repita as rodadas em Bluetooth e alto-falante separadamente. Anote a saída efetiva de mídia e a rota da chamada, que podem diferir.

## Controles sem chamada

1. Rode A01, A02, A03 e novamente A02. Guarde os dois JSON do A02. A atribuição é verificada localmente. A02 confere permissões e A03 localiza APIs. Só a captura efetiva testa o registro e a leitura.
2. Em A04, espere o contador iniciar e fale uma frase por pelo menos 5 s. Escute Minha voz. Confirme apenas se entender sua frase. Confira MIC_REQUEST, BUFFER_MIN, MIC_ACTUAL, FORMAT, READY e SILENCED. RETRY registra tentativas antes da partida. A ordem é 48 kHz mono e estéreo, 44,1 e 16 kHz mono e taxa automática mono (0). Há uma única partida por fonte. O WAV permanece em 48 kHz mono.
3. Em A05, pause outras mídias e reduza o volume. O tom de 440 Hz começa no preparo e alterna 1 s de som e 1 s de pausa. A janela de gravação dura 15 s. Procure TONE:ADVANCING antes de POLICY_RESULT_0 e READY da fonte 2. Confira referência440 e ouça a faixa Mídia. O detector exige pelo menos 14 s de janela analisada e 80% de acertos tanto no tom quanto nas pausas, descontando transições. A análise admite defasagem. Ela não comprova captura de voz remota.
4. Se falhar, preserve os JSON e a rota. Diferencie falha do reprodutor, registro da política, criação do gravador, ausência de amostras, silenciamento e padrão ausente. STEREO registra picos RMS por canal e quantos blocos usaram o lado mais forte por cancelamento, incluindo o preparo. Não atribua a causa ao Android só pelo erro de construção. A08 pode ser testado separadamente com autorização local da tela inteira.

## Chamada de ensaio

Após os controles, com todos de acordo, rode A06 com a outra pessoa falando e A07 com 5 s de fala local, 5 s remota e 5 s de fala conjunta. Confirme que o outro lado continua ouvindo você e escute cada faixa. Pare se a comunicação for interrompida. Execute T01 a T04 conforme o README, em Teams e Meet, com Bluetooth e alto-falante em sessões separadas. Autorize a gravação local da tela no Android sem usar Apresentar na chamada. Confira o vídeo e a sincronia. Registre vazamento acústico como dúvida, especialmente no alto-falante.

Mantenha gravações e diagnósticos privados. Não publique arquivos de teste.
