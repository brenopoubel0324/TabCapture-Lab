# TabCapture Lab 0.1.2 • reteste privado

> Roteiro histórico. Para a versão de teste atual, use o [roteiro da 0.1.3](reteste-0.1.3.md).

A revisão de teste usa o pacote lab.tab.capture, código 3. O APK de referência é o 0.1.1, código 2. Confira assinatura e SHA-256 antes da atualização no mesmo perfil. Preserve a instalação, os dados e o histórico. Pare se o Android rejeitar a assinatura. O link de release e os comandos de download da versão anterior destinam-se apenas à 0.1.1.

## Primeira rodada, sem chamada

1. Confirme versão 0.1.2 no painel e presença de uma sessão anterior no Histórico. Inicie o provedor via ADB. Rode A01, A02, A03 e repita A02 logo depois. Guarde o JSON de ambos os A02, inclusive quando a segunda tentativa interna passar.
2. Rode A04. Fale por cinco segundos e ouça a faixa Minha voz. Baixe o volume e rode A05. Confira o tom de 440 Hz na faixa Mídia. Para cada teste, confira tempo, eventos e reprodução. Não basta o medidor se mover.
3. Se qualquer um falhar, exporte o JSON e registre a saída em uso. Não conclua que há bloqueio de chamada. O A08 é independente e requer autorização de tela. Cancelamento deixa esse teste pendente.

## Segunda rodada, após os controles

Com uma chamada de ensaio ativa e concordância de todos, use Bluetooth primeiro. Rode A06 com o participante falando e A07 em três intervalos de cinco segundos. Primeiro fale sozinho, depois só a outra pessoa e por fim ambos. Confirme a comunicação nos dois sentidos e ouça as faixas separadas. Em seguida use o roteiro de 60 segundos do README para Teams e Meet, primeiro com Bluetooth e depois com alto-falante. Pare se a outra pessoa deixar de ouvir você. A ausência de sinal em A06 fora de chamada não é conclusiva.

## Diagnóstico

- CONNECT registra tentativa e etapa da conexão. Uma falha transitória admite uma nova tentativa antes de começar a captura.
- Nos eventos, 0 é microfone, 1 é comunicação e 2 é mídia. STEP identifica a etapa. RETRY preserva o erro da primeira configuração do microfone. FORMAT mostra taxa, canais, codificação e estado do gravador de entrada. O arquivo resultante permanece em 48 kHz mono PCM 16 bits.
- ERROR identifica etapa, tipo de exceção e quadro de origem quando disponível. SINK_BUILD_CONTEXT usa a sobrecarga com AudioRecord.Builder. SINK_BUILD_LEGACY indica ausência dessa sobrecarga. READY só aparece após amostras.
- As mensagens livres de exceção não são exportadas. Revise os relatórios antes de compartilhar em privado. Não publique diagnósticos, gravações ou identificadores.
