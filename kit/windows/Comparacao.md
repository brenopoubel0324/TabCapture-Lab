# Nota da candidata 0.1.4

A comparação abaixo descreve a base 0.1.3. A candidata já deixa o Android dimensionar o buffer quando o mínimo é inválido. Confira BUFFER_DEFAULT, BUFFER_NATIVE e BUFFER_ACTUAL em frames. A tentativa nativa não repete a consulta depois de construir o gravador. O diagnóstico não amplia permissões.

# O que o código permite concluir

Base da análise: [TabCapture 0.1.3](https://github.com/brenopoubel0324/TabCapture-Lab/blob/f3a37da/src/main/java/lab/tab/ShellAudio.kt), scrcpy v5.2 e Android Open Source Project, tag android-17.0.0_r1. O código aberto do Android é uma referência. Não demonstra qual política a Samsung compilou nem as configurações das versões instaladas do Teams e Meet.

## A04 • possível falso negativo

O [scrcpy](https://github.com/Genymobile/scrcpy/blob/v5.2/server/src/main/java/com/genymobile/scrcpy/audio/AudioDirectCapture.java#L39-L54) pede microfone estéreo de 48 kHz, PCM16, e configura oito vezes o mínimo se a consulta for positiva. Caso contrário deixa o Android dimensionar. A 0.1.3 já tenta esse formato depois do mono, com outro limite de buffer. Mudar o multiplicador sem medir não tem benefício demonstrado.

O ponto relevante está em ShellAudio.kt, linhas 173–199. Para taxas explícitas, mínimo não positivo impede construir o gravador. Na última tentativa, taxa automática, o gravador pode ser criado e inicializado e ainda assim ser descartado se a consulta posterior falhar. O [Builder do Android](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/media/java/android/media/AudioRecord.java#1055) admite tamanho automático. A consulta de tamanho e a construção são operações distintas.

**Na prévia 0.1.3** procure no JSON a sequência MIC_REQUEST_0_1, MIC_ACTUAL com estado 1 e depois BUFFER_MIN com retorno negativo ou zero, sem RECORD_START. Se aparecer, priorize na próxima candidata a validação do tamanho efetivo em frames e da leitura do gravador já inicializado. Preserve o erro de consulta e nunca repita uma recusa de permissão. Se a falha estiver em MIC_BUILD, essa explicação não se aplica. Não há evidência de que o defeito ocorreu no Tab.

## A05 • mídia

O [scrcpy](https://github.com/Genymobile/scrcpy/blob/v5.2/server/src/main/java/com/genymobile/scrcpy/audio/AudioPlaybackCapture.java#L38-L137) define o papel de reprodução e seleciona vários usos. O TabCapture isola mídia e comunicação. O [Android infere esse papel](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/media/java/android/media/audiopolicy/AudioMixingRule.java#698) da regra de uso. As máscaras estéreo [são equivalentes](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/media/java/android/media/audiopolicy/AudioMix.java#639). Nenhuma das duas diferenças, isoladamente, explica a exceção anterior.

A [sobrecarga simples](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/media/java/android/media/audiopolicy/AudioPolicy.java#1031) do scrcpy também delega ao método com Builder no Android 17. A 0.1.3 passa contexto e buffer próprios. A política [é revalidada antes do uso](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/media/java/android/media/audiopolicy/AudioPolicy.java#761). Observe a primeira etapa ausente entre TONE:ADVANCING, POLICY_RESULT_0, SINK_BUILD_CONTEXT ou LEGACY, FORMAT, RECORD_STARTED, READY e referência440. Um erro no sink não demonstra que a mídia foi silenciada. Um tom válido só comprova a captura desse estímulo.

## A06 e A07 • duas decisões separadas

- A permissão de comunicação já era solicitada pelo Shell no [Android 14](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-14.0.0_r1/packages/Shell/AndroidManifest.xml#803) e continua no [17](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/packages/Shell/AndroidManifest.xml#907). O manifesto não prova concessão em um aparelho.
- Para comunicação, o [serviço de áudio](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/services/core/java/com/android/server/audio/AudioService.java#15289) verifica permissões. A [política nativa](https://android.googlesource.com/platform/frameworks/av/+/refs/tags/android-17.0.0_r1/services/audiopolicy/common/managerdefinitions/src/AudioPolicyMix.cpp#430) exclui fluxos NO_SYSTEM_CAPTURE nesse tipo de mix. Uma chamada pode usar outra classificação. JSON silencioso não revela qual flag um aplicativo adotou.
- Para o microfone, [a política de concorrência](https://android.googlesource.com/platform/frameworks/av/+/refs/tags/android-17.0.0_r1/services/audiopolicy/service/AudioPolicyService.cpp#1059) considera clientes ativos, privacidade, dono da comunicação e AppOps. REMOTE_SUBMIX é fonte virtual. [Nesta revisão](https://android.googlesource.com/platform/frameworks/av/+/refs/tags/android-17.0.0_r1/services/audiopolicy/service/AudioPolicyInterfaceImpl.cpp#880), CAPTURE_AUDIO_OUTPUT ainda conta para a exceção de concorrência. A nova permissão também pode contar, dependendo da configuração. Isso não garante microfone audível.
- O [servidor scrcpy](https://github.com/Genymobile/scrcpy/blob/v5.2/server/src/main/java/com/genymobile/scrcpy/Server.java#L119-L135) escolhe uma fonte por sessão. Veja as [opções documentadas](https://github.com/Genymobile/scrcpy/blob/v5.2/doc/audio.md). O comparativo separa os caminhos. O A07 é que testa a coexistência.

Se nenhuma rota fornecer voz remota digital, a gravação nativa autorizada da reunião, quando disponível, é uma alternativa para preservar as falas. Pode exigir armazenamento em nuvem e não satisfaz o requisito de gravar a tela localmente. O alto-falante pode produzir vazamento acústico. Não classifique esse resultado como duas faixas independentes.
