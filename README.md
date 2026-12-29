# TabCapture Lab 0.1.3 • teste privado

[Roteiro da candidata 0.1.3](docs/reteste-0.1.3.md). A release pública vinculada abaixo é a 0.1.1.

Experimento local para o Galaxy Tab S10+ com Android 17. Pacote `lab.tab.capture`, Android 14 ou superior. A compatibilidade do áudio de chamadas depende do sistema, do firmware e do aplicativo. O teste não usa root nem um PC. Use uma reunião de ensaio com autorização de todos e de acordo com as regras da organização.

### Atualização da versão de teste

A 0.1.1 (código 2) mantém o pacote e a chave experimental da 0.1.0. Se você instalou o APK assinado original, escolha **Atualizar** sem desinstalar. APKs de desenvolvimento com outra assinatura não são compatíveis com essa atualização. As sessões anteriores continuam no histórico. Repita o A07 e os testes integrados antigos, pois o cálculo de tamanho das faixas falhava a partir de 44.740 ms. Não é possível recuperar arquivos já apagados pela 0.1.0.

[Baixar a release 0.1.1](https://github.com/brenopoubel0324/TabCapture-Lab/releases/tag/0.1.1) · [Roteiro de instalação e testes via ADB](docs/testes-adb.md)

## Como preparar o Tab

1. Instale o [Shizuku oficial](https://shizuku.rikka.app/download/) e o APK assinado do TabCapture Lab. Se o Android pedir, autorize a instalação somente para a fonte usada e retire a autorização em seguida. Não desative proteções corporativas.
2. Se o Shizuku já está rodando por ADB, pule o pareamento. Caso contrário, conecte-se a uma rede Wi-Fi de confiança. Nas configurações da Samsung, abra Sobre o tablet → Informações do software e toque sete vezes em Número da compilação para ativar Opções do desenvolvedor.
3. Nas Opções do desenvolvedor, ative Depuração sem fio. No Shizuku, use Pareamento. Escolha Parear dispositivo com código na Depuração sem fio e informe o código na notificação do Shizuku. Volte ao Shizuku e toque em Iniciar. Consulte o [guia do projeto](https://shizuku.rikka.app/guide/setup/) se os nomes mudarem. Pode ser preciso iniciá-lo de novo após reiniciar o Tab.
4. Abra o TabCapture Lab. Em Individual, toque em A01, depois A02 e autorize o Shizuku apenas para o app que acabou de instalar. Execute A03. Procure os detalhes em Histórico. O UID esperado é 2000. A verificação de permissões e dos métodos principais é preliminar.
5. Tenha pelo menos 200 MB livres por teste completo. Use o mesmo perfil Android para os apps. Silencie notificações de terceiros e retire conteúdo privado da tela. Deixe as notificações do TabCapture ativas para acompanhar os passos e parar. Se a política do dispositivo bloquear a operação, registre o erro e interrompa o teste.

## Primeira rodada

- Fora da chamada, use A04 e fale por 5 segundos. A05 alterna um tom de 440 Hz e pausas de um segundo desde o preparo para testar mídia. Abaixe o volume primeiro. A08 testa apenas vídeo. Autorize a captura local da tela inteira na caixa do Android. O conteúdo é gravado no Tab. Não acione Apresentar ou Compartilhar no Teams ou Meet.
- Entre na chamada combinada, confira se ambos se escutam e use fone Bluetooth primeiro. No TabCapture, rode A06 com a outra pessoa falando e A07 com ambos. O cronômetro começa depois da primeira amostra de cada fonte. O preparo descarta o áudio inicial e tem limite de 8 s após a conexão do serviço. No A07, fale sozinho de 0 a 5 s, deixe a outra pessoa falar de 5 a 10 s e falem juntos de 10 a 15 s. Combine a sequência antes e acompanhe a notificação. Retorne à chamada em cada teste. Confira as faixas isoladas após a chamada, evitando reproduzi-las para os participantes.
- Em Integrado, marque a plataforma e a saída já escolhida na reunião. A seleção registra a intenção. O app não altera a rota do áudio. A plataforma é informada manualmente. Selecione Iniciar e aceite a captura da tela inteira. A caixa de diálogo do Android pode usar o termo compartilhamento para a autorização local. Não há transmissão pelo TabCapture.
- Volte ao Teams ou Meet e siga o relógio abaixo. Evite mudar a orientação e a rota durante esses 60 segundos. Um toque curto de vibração pode marcar as etapas se o sistema permitir. Pare na notificação se a outra pessoa deixar de ouvir você. A combinação pode demorar após a gravação.

| Tempo | Ação |
|---|---|
| 0 a 10 s | Volte à reunião |
| 10 a 20 s | Fale números em ordem crescente |
| 20 a 30 s | Só a outra pessoa fala nomes de cidades |
| 30 a 40 s | Repitam as duas sequências juntos |
| 40 a 50 s | Silêncio |
| 50 a 60 s | Conversem e movam algo visível na tela |

Repita para Teams com Bluetooth (T01), Teams com alto-falante (T02), Meet com Bluetooth (T03) e Meet com alto-falante (T04).

## Conferência e diagnóstico

Em Histórico, abra a sessão, ouça Minha voz e Comunicação separadamente e veja o Vídeo combinado. Verifique se a imagem está visível. Confirme com a outra pessoa se a chamada foi preservada. Ouvindo com fones, a faixa Comunicação deve conter as cidades, inclusive quando você conta junto. Se a voz remota aparecer apenas no microfone com alto-falante, não há evidência de captura digital. Use Registrar falha se a conferência não passar.

A faixa Comunicação inclui apenas USAGE_VOICE_COMMUNICATION. Um app pode reproduzir voz em outra categoria ou impedir a captura. O teste de mídia sozinho não responde à pergunta. Os valores de nível são RMS por segundo em dBFS, com piso de −100. A análise usa blocos de 20 ms acima de −58 dBFS. É preciso acumular 1 s de atividade na faixa esperada em cada etapa individual e 1 s de atividade simultânea durante a etapa conjunta. O teste examina semelhança em janelas de 0,5 s com atrasos de até 200 ms nas duas direções. Correlação absoluta de pelo menos 0,85 na verificação refinada indica possível duplicação. Essas heurísticas podem confundir ruído com fala ou deixar passar eco distorcido. Só aprove manualmente após ouvir as duas faixas e confirmar a conversa com o participante. O alinhamento usa timestamps monotônicos e estimativas quando indisponíveis. A sincronia audiovisual abaixo de 200 ms continua pendente de medição externa.

A indicação de silenciamento pelo Android depende do estado fornecido por AudioRecord. O evento SILENCED:unknown significa que o sistema não forneceu a informação. O silêncio nas amostras, por si só, não comprova bloqueio. Se algum gravador não confirmar o encerramento em até 3 s, o resultado fica inconclusivo e o processamento normal não começa.

Se o teste falhar ou ficar inconclusivo com amostras disponíveis, abra a sessão e escolha **Recuperar áudio em WAV**. O app tenta reconstruir cada faixa pelos blocos completos que restaram, sem alterar o resultado da sessão. A recuperação não recria vídeo nem áudio que deixou de ser capturado. Os originais brutos preservados ocupam espaço até você excluir a sessão. Exporte o que quiser guardar antes de excluí-la.

Use Copiar diagnóstico ou Exportar JSON para devolver o resultado, inclusive falhas. Canais 0, 1 e 2 indicam microfone, comunicação e mídia. Os códigos de rota são tipos de AudioDeviceInfo do Android. Em geral 2 indica alto-falante, 7 Bluetooth SCO e 26 BLE headset. READY registra o dispositivo de entrada de cada gravador, que pode ser uma fonte virtual. A rota de comunicação é registrada à parte. O relatório inclui modelo, firmware e horários, sem amostras, nomes, imagens ou número de série. Revise antes de compartilhar.

Os arquivos ficam no espaço privado do app. Exportar abre o seletor do Android. Se desejar manter tudo local, escolha armazenamento interno. Excluir sessão não apaga cópias já exportadas. Ao terminar, revogue a autorização no Shizuku, pare o serviço do Shizuku se não o utilizar e desligue a depuração sem fio.

## Compilação

JDK 21, Android SDK Platform 37.0, Build Tools 36.0.0 e 37.0.0, platform-tools. Defina ANDROID_HOME e execute `./gradlew testDebugUnitTest lintDebug assembleDebug`. A saída de teste é `build/outputs/apk/debug/TabCapture-debug.apk`. Para distribuição, use `./gradlew assembleRelease` e assine o APK com apksigner e uma chave própria. A chave experimental privada está fora do projeto. Uma assinatura diferente exige desinstalar a versão anterior, o que apaga os arquivos privados. Exporte antes.

As verificações JVM cobrem lógica de sinal, alinhamento de PCM, WAV, interrupções e classificação. O funcionamento de Binder, APIs internas, codecs, instalação, rotas, notificações e concorrência precisa de validação no aparelho. O app não possui permissão INTERNET. As fontes de referência são [Shizuku API](https://github.com/RikkaApps/Shizuku-API), [scrcpy 5.2](https://github.com/Genymobile/scrcpy/blob/v5.2/server/src/main/java/com/genymobile/scrcpy/audio/AudioPlaybackCapture.java) e [MediaProjection](https://developer.android.com/media/grow/media-projection).
