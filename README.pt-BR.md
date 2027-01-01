<h1><img src="docs/images/mark.svg" width="40" height="40" alt="" align="center"> TabCapture Lab</h1>

[![Android 14+](https://img.shields.io/badge/Android-14%2B-102431?labelColor=18554f)](build.gradle) [![0.1.4](https://img.shields.io/badge/Pr%C3%A9via-0.1.4-51e4be?labelColor=102431)](https://github.com/brenopoubel0324/TabCapture-Lab/releases/tag/0.1.4)

[English](README.md) · [Baixar a prévia 0.1.4](https://github.com/brenopoubel0324/TabCapture-Lab/releases/tag/0.1.4) · [Roteiro de testes](docs/guia.md)

> **Vai testar o app?** Escolha a **0.1.4** acima. O link **Latest** do GitHub ainda leva à 0.1.1 porque a 0.1.4 é uma prévia.

**Um tablet Android consegue gravar as duas vozes de uma chamada junto com a tela?** O TabCapture Lab permite testar microfone, mídia, áudio de comunicação e tela separadamente antes de combinar as fontes.

No Galaxy Tab S10+ com Android 17, o microfone, o tom de referência e a gravação de tela funcionaram em testes separados. **A captura das duas vozes no Teams e no Meet ainda precisa de validação.**

## Resultados no Galaxy Tab S10+

Versão 0.1.3 · Android 17 · alto-falante selecionado · fora de chamada

Usamos o **Shevery** como serviço compatível com Shizuku. O app indicou API Shizuku 14 e UID 2000 do shell. Na interface, essa conexão aparece como **Shizuku**.

| Teste | Resultado observado |
| --- | --- |
| A01–A03 · Preparação | O serviço conectou, as duas verificações de permissões passaram e o app localizou as APIs de áudio. |
| A04 · Microfone | A frase ficou clara na reprodução. O app registrou 20 ms de lacunas em 15 segundos de áudio mono a 48 kHz. |
| A05 · Mídia | O detector reconheceu 100% dos intervalos esperados de tom de 440 Hz e de pausa. O app registrou 66 ms de lacunas em 15 segundos. |
| A08 · Tela | O vídeo sem som reproduziu normalmente. Foram 88 quadros em 15 segundos com pouco movimento na tela. |
| A06–A07 · Comunicação | Falta testar a voz remota e as duas pessoas falando ao mesmo tempo. |
| T01–T04 · Gravação integrada | Falta testar Teams e Meet com Bluetooth e alto-falante, conferir o sincronismo e verificar se o outro participante continua ouvindo. |

O tom do A05 é gerado pelo próprio app. O áudio de chamadas usa outro caminho. O teste de tela também deixa em aberto a fluidez em movimento e o sincronismo com o áudio.

## Primeiro teste

Use Android 14 ou superior, um serviço compatível com Shizuku iniciado via ADB sem root e cerca de 200 MB livres por teste integrado. A compatibilidade varia conforme o aparelho, o firmware e o app de chamadas.

1. Se ainda não tiver um serviço compatível em execução, [configure o Shizuku](https://shizuku.rikka.app/guide/setup/). A depuração sem fio permite fazer isso sem PC.
2. Baixe o [APK assinado de teste](https://github.com/brenopoubel0324/TabCapture-Lab/releases/download/0.1.4/TabCapture-Lab-0.1.4.apk) e compare o SHA-256 com o [arquivo de verificação](https://github.com/brenopoubel0324/TabCapture-Lab/releases/download/0.1.4/TabCapture-Lab-0.1.4.sha256). A 0.1.4 é uma compilação Debug com o mesmo certificado da 0.1.3. A atualização no tablet ainda precisa de validação. [Kit Windows](https://github.com/brenopoubel0324/TabCapture-Lab/releases/download/0.1.4/Diagnostico-Windows-0.1.4.zip)
3. Em **Individual**, execute A01 → A02 → A03 → A02. Autorize o serviço para o TabCapture Lab. Confira cada resultado em **Histórico**.
4. Comece fora de chamada. Fale por cinco segundos no A04. Abaixe o volume e pause outras mídias antes do A05. No A08, oculte dados pessoais antes de autorizar a captura da tela inteira. Confira as gravações em **Histórico**.

## Ensaio em chamada

Combine o teste com todos os participantes, obtenha o consentimento de cada um e respeite as regras da organização. Comece com fones Bluetooth para reduzir o som do alto-falante que chega ao microfone. No A06, peça à outra pessoa que fale. No A07, fale por cinco segundos, deixe a outra pessoa falar por cinco e falem juntos nos cinco finais.

Pare se a outra pessoa deixar de ouvir você. Escute cada faixa após a chamada antes de passar ao teste **Integrado** de 60 segundos. Escolha a saída no app da reunião. O TabCapture apenas registra sua escolha. Autorize a captura local no Android e mantenha desativado o compartilhamento de tela da reunião.

## Arquivos e diagnóstico

As gravações ficam na área privada do app até a exportação. O app não solicita acesso à internet. Para manter as cópias no aparelho, escolha o armazenamento local ao exportar. Revise dados do dispositivo e horários no JSON antes de compartilhar. Preserve a privacidade das gravações e dos relatórios brutos.

[Configuração, recuperação e compilação](docs/guia.md) · [Avisos de terceiros](notices/README.md)
