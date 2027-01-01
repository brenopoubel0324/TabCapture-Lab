# TabCapture Lab 0.1.4 • notas da prévia

Base 45c88d7917f11e716c82256ff9a32961745793e7. Pacote lab.tab.capture, código 5. Nada muda no esquema do histórico, nas permissões do manifesto ou na prioridade das rotas. Os resultados físicos anteriores correspondem à 0.1.3.

## Prévia no GitHub

[Arquivos de teste](https://github.com/brenopoubel0324/TabCapture-Lab/releases/tag/0.1.4) · [Guia de uso](guia.md) · [Kit Windows](../kit/windows/LEIA-ME.md)

O APK Debug corresponde à revisão `61c131312951fba05280d868a8cc141e5d4927c1`. A assinatura experimental é a mesma da 0.1.3.

| Arquivo | SHA-256 |
| --- | --- |
| TabCapture-Lab-0.1.4.apk | `6db0a9ebdf777d025526fdb8d7ffe5bcaaab2bc93806ed55f1d1394fbfa24cda` |
| Diagnostico-Windows-0.1.4.zip | `c76f230b078aee0524788f683f6d7b56991e65d37d88ddd43e5413b5e07b6185` |

## Como revisar sem aparelho

- No código recuperado, execute `bash gradlew testDebugUnitTest lintDebug assembleRelease` com JDK 17 ou compatível, SDK Android 37 e as dependências do projeto disponíveis. A montagem local gera um APK sem assinatura. Não instale esse arquivo sobre a prévia.
- Rode `node kit/tests/analyzer.cjs` e `pwsh -NoProfile -File kit/tests/permissions.ps1` para exercitar o HTML e os parsers com dados fictícios. A verificação opcional de interface `node kit/tests/offline.cjs` usa Playwright e /usr/bin/chromium no Linux.
- O kit distribuível é o conteúdo de kit/windows. O HTML não depende do PowerShell. A consulta do aparelho é opcional e não faz parte dos testes automatizados.

## Contrato do relatório

1. Na versão 0.1.4, sinal, ativosMs, medidosMs e rmsDb complementam cada faixa. A classificação PCM separa ausência de blocos, zeros medidos, nível baixo, atividade breve e pelo menos 1 s de atividade. A 0.1.3 fornece apenas níveis agregados para essa análise. O leitor aceita ambas e sinaliza campos incompletos.
2. shell.uid é o UID do processo do serviço. Cada permissão é consultada depois de remover a identidade Binder do chamador, com o PID e UID reais. Uma falha de consulta vira null. A ausência isolada de BYPASS não barra o teste. O AppOp é uma observação momentânea. Veja a referência AOSP em kit/windows/Comparacao.md.
3. janelas contém as duas faixas para cada etapa, evidência de atividade cruzada e comparação de similaridade quando há dados. A correlação não identifica locutores. A sobreposição continua restrita à fala conjunta. O áudio das duas pessoas ainda requer escuta.
4. BUFFER_MIN mantém o retorno bruto. BUFFER_DEFAULT identifica a decisão de deixar o Builder dimensionar uma configuração explícita. BUFFER_NATIVE identifica taxa automática. BUFFER_ACTUAL indica tamanho efetivo em frames. Há no máximo cinco configurações de microfone e nenhuma repetição depois de iniciar. SecurityException não ativa negociação. Um sink legado depende do dimensionamento interno da plataforma.
5. iniciouN registra RECORDSTATE_RECORDING verificado. amostrasN pode incluir preparo. Os níveis vêm da faixa gravada. confirmações pode registrar sim, não ou pendente, inclusive sem aprovar uma captura que falhou. Preservar comunicação depende da resposta do interlocutor. Os relatórios antigos não ganham confirmações presumidas.
6. rotaSolicitada expressa a intenção. saídasComunicação contém mudanças da saída observada uma vez por segundo em modo de comunicação, após a preparação de 10 s nos integrados. O app não muda a rota. A2DP isolado não prova saída da chamada. entradaN separa o MIC do mix virtual com tipos Android observados na janela. Ausência de prova deixa a compatibilidade em null. Um dispositivo selecionado pelo sistema não comprova que o interlocutor foi ouvido.

## Revisão posterior a 2bf8744

- O leitor calcula a estimativa RMS a partir dos segundos da própria janela. Uma classificação global não preenche fases ausentes. Quando faltam valores RMS necessários, a janela fica sem medição. A falta de detalhe na 0.1.4 gera aviso.
- A06, A07 e testes integrados exigem a saída escolhida em todas as observações válidas, sem amostra de rota desconhecida. O histórico mantém aprovações anteriores. Uma sessão pendente sem prova da rota continua disponível para escuta, sem nova aprovação.
- A02 e o kit sinalizam AppOps deny, ignore e errored mesmo com RECORD_AUDIO concedida. O modo foreground depende do estado do processo. Um modo desconhecido permanece desconhecido.
- Para blocos repetidos ou com tempo regressivo, a última escrita prevalece no PCM. Cobertura, lacunas e pico são recalculados sobre as posições finais. A tolerância de 50 ms continua valendo para timestamps crescentes. Os testes cobrem recuo curto, sobreposição parcial, preenchimento de lacunas e limites da sessão.

## Limites

A04, A05 e A08 foram relatados como bem-sucedidos fora de chamada na prévia 0.1.3. Isso não valida o código novo. A06, A07 e T01–T04 permanecem pendentes de ensaio consentido. Não há gravações nem diagnósticos reais no pacote.
