# Tarefa para o agente local • TabCapture Lab 0.1.1

> Roteiro histórico. Para a versão de teste atual, use o [roteiro da 0.1.3](reteste-0.1.3.md).

Instale o APK assinado da release 0.1.1 via ADB no Galaxy Tab S10+ do usuário e valide a captura local de tela e das duas vozes no Teams e no Meet. Use o computador para instalação e diagnóstico. A gravação deve ocorrer no Tab, sem root, espelhamento no computador ou compartilhamento da tela com a reunião. Leia também o [guia de uso e o roteiro de 60 segundos](guia.md#primeira-rodada).

## Download

Baixe o [APK assinado](https://github.com/brenopoubel0324/TabCapture-Lab/releases/download/0.1.1/TabCapture-Lab-0.1.1.apk) e o [SHA-256](https://github.com/brenopoubel0324/TabCapture-Lab/releases/download/0.1.1/TabCapture-Lab-0.1.1.sha256) da [release 0.1.1](https://github.com/brenopoubel0324/TabCapture-Lab/releases/tag/0.1.1). Em um diretório vazio, com GitHub CLI, GNU coreutils e Android Build Tools no PATH, use

```bash
gh release download 0.1.1 --repo brenopoubel0324/TabCapture-Lab --pattern 'TabCapture-Lab-0.1.1.*'
sha256sum -c TabCapture-Lab-0.1.1.sha256
apksigner verify --print-certs TabCapture-Lab-0.1.1.apk
adb devices -l
```

## Antes de instalar

- Código de referência em https://github.com/brenopoubel0324/TabCapture-Lab/tree/4b4957faaa887a3b393c50b0f31385a862e40dc1. Use o APK fornecido. A chave privada não está no Git.
- Verifique o SHA-256 do arquivo, 839a08b305c328b196fcb1459facd64176f803a787b1b6d373afb8db5d523026, e o certificado SHA-256, edfc61e0e20e29d0ea8c7396b596a8045b38e058274ab615908dd22e3d56deb2, com apksigner verify --print-certs.
- Confira adb devices -l e identifique o serial do Tab, modelo, versão real do Android e perfil principal. Use esse serial em todas as operações. Deixe o usuário autorizar o computador no Tab.
- Use o executor ADB de instalação da skill mobile-release quando disponível. Informe o serial, pacote lab.tab.capture, versionCode 2 e o certificado acima. Preserve os dados e o histórico da versão anterior. Não desinstale, não limpe dados e não faça downgrade. Em caso de assinatura incompatível, registre o impedimento. Se não houver executor local, use os comandos abaixo após confirmar o dispositivo e o perfil ativo. Interrompa se o APK ou certificado divergir.
- Confirme a versão 0.1.1 instalada com dumpsys package lab.tab.capture e abra lab.tab.capture/lab.tab.Main. Inicie o Shizuku via ADB usando as instruções da versão instalada. Verifique UID 2000.

Substitua SERIAL pelo identificador do Tab. Use a linha de instalação somente se ela ainda estiver pendente. Confira o resultado de cada comando antes do seguinte.

```bash
adb -s SERIAL shell getprop ro.product.model
adb -s SERIAL shell getprop ro.build.version.release
adb -s SERIAL shell am get-current-user
adb -s SERIAL install -r --user current TabCapture-Lab-0.1.1.apk
adb -s SERIAL shell dumpsys package lab.tab.capture
adb -s SERIAL shell am start -n lab.tab.capture/lab.tab.Main
```

## Testes e evidências

1. Com o usuário presente, realize A01–A05 e A08. Deixe o usuário conceder as permissões e a projeção local no Android. Verifique reprodução do microfone, do tom de mídia e do vídeo.
2. Com um segundo participante de acordo, execute A06 e A07 em cada plataforma, primeiro via Bluetooth. No A07 fale localmente de 0 a 5 s, só o participante remoto de 5 a 10 s e ambos de 10 a 15 s.
3. Execute T01 Teams Bluetooth, T02 Teams alto-falante, T03 Meet Bluetooth e T04 Meet alto-falante seguindo os 60 s do guia. Confira a rota real. Interrompa se a outra pessoa deixar de ouvir o usuário. Sem chamada ou autorização, registre a etapa pendente.
4. Após a chamada, confira na reprodução individual se as vozes são distintas e estão presentes juntas na etapa combinada. Confira tela, áudio e sincronismo do MP4. Peça ao participante confirmação de que ouviu o usuário. Um arquivo gerado ou dois medidores ativos não comprovam sucesso.
5. Para cada tentativa registre aplicativo, rota, versão, teste, sobreposição em ms, perdas, silenciamento, erro e resultado manual. Salve os diagnósticos localmente com Exportar JSON. Se houver falha de processamento, use Recuperar áudio em WAV e preserve os originais. Não publique diagnósticos, gravações, serial ou dados pessoais no GitHub.
6. Entregue uma tabela com resultados por cenário, falhas reproduzidas e pendências. Separe limitação do sistema, problema do aplicativo e resultado inconclusivo. Deixe configurações temporárias de depuração como estavam ao começar.


## Relatório local

| Cenário | Rota observada | Voz local | Voz remota | Sobreposição (ms) | Chamada preservada | Vídeo e sincronia | Resultado |
|---|---|---|---|---|---|---|---|
| T01 Teams Bluetooth | | | | | | | |
| T02 Teams alto-falante | | | | | | | |
| T03 Meet Bluetooth | | | | | | | |
| T04 Meet alto-falante | | | | | | | |

Adicione as conclusões de A01–A08 e os motivos de qualquer teste pendente. Só aprove uma combinação depois da conferência das duas vozes separadas e simultâneas.
