# TabCapture Lab • kit de revisão 0.1.4 para Windows

O leitor HTML funciona offline com os JSON da prévia 0.1.3 e da candidata 0.1.4. Extraia o ZIP inteiro. Para inspecionar arquivos existentes, abra TabCapture-Diagnostico-0.1.4.html e selecione os JSON exportados por Histórico. O exemplo é sintético. O leitor não precisa de ADB. Não envie dados pessoais nem gravações.

## Leitura dos resultados

- O contorno laranja sinaliza evidência ausente ou problema a revisar. O azul não significa aprovação. O resultado gravado pelo app é mantido.
- Uma leitura pode conter apenas zeros. Silêncio digital aparente nos arquivos antigos usa o piso de −100 dBFS, inclusive valores menores. Sem medição, volume baixo e silenciamento informado pelo Android são situações distintas. A versão antiga pode ter preenchido lacunas com zeros. Confira também lacunasMs.
- Na 0.1.4, o app mede blocos de 20 ms acima de −58 dBFS e exige ao menos 1 s ativo por janela para marcar sinal útil. Para a 0.1.3, a aproximação usa segundos RMS completos. A classificação não reconhece palavras. Semelhança por 500 ms sugere eco ou duplicação. Atividade na faixa que deveria estar quieta também pode ser ruído.
- A07 mede 0–5, 5–10 e 10–15 s. T01 a T04 medem 10–20, 20–30 e 30–40 s. Em ordem, fala local, remota e simultânea. Confira as duas faixas em cada janela.
- A rota esperada é uma escolha do ensaio. A saída é amostrada em modo de comunicação. A entrada MIC é observada separadamente. Tipos comuns são 15 para microfone interno, 7 para SCO, 26 para Bluetooth LE e 25 para submix remoto. A fonte virtual da faixa Comunicação não determina o alto-falante físico. Valores ausentes ou 0 são desconhecidos.
- Escuta e preservação da conversa são respostas humanas independentes. Pendente não significa falha. Um resultado manual antigo não cria respostas novas.

### Alertas da revisão

- “Estimativa RMS” usa apenas os segundos da fase indicada. Se faltar algum segundo, a janela fica sem medição. Os detalhes de uma janela da 0.1.4 têm prioridade sobre a estimativa.
- A06, A07 e os integrados só podem receber nova aprovação se a saída observada corresponder à escolhida. Uma rota desconhecida exige repetir a sessão para validar a saída. Isso inclui históricos da 0.1.3 sem informações suficientes. É possível salvar respostas sem aprovar a gravação.
- Quando AppOps retorna deny, ignore ou errored, o leitor alerta mesmo com a permissão concedida. O PowerShell lista restrições encontradas em AlertasAppOps, separando shell e app. Lista vazia não comprova acesso. Confira também os modos individuais.
- Na nova revisão, sobreposições por recuo de tempo contam uma vez no áudio reconstruído. O kit não recalcula PCM de gravações antigas.

## Consulta opcional futura com aparelho autorizado

O script abaixo depende de um aparelho conectado. Ele não é necessário para revisar a candidata. Mantenha Permissoes.ps1 e Preflight-Tab.ps1 juntos.

Extraia o ZIP. Use um Tab S10+ autorizado para depuração USB e a cópia de adb.exe do Android SDK Platform-Tools. No PowerShell aberto na pasta extraída, execute uma das opções abaixo, ajustando o caminho do SDK se necessário.

```powershell
.\Preflight-Tab.ps1 -Adb 'C:\Android\platform-tools\adb.exe'
# Se adb estiver no PATH, para salvar o resumo no PC
.\Preflight-Tab.ps1 -Json | Set-Content -Encoding UTF8 .\ambiente.json
```

O script só faz consultas. Não inicia Shizuku, não instala nem concede permissões, não grava áudio, não lê contatos e não usa logcat. Consulta informações de dois pacotes e descarta a saída bruta. ADB precisa estar autorizado previamente. Siga a política de scripts do computador. O filtro aceita modelos SM-X820, X826 e X828 com sufixos. Para outros modelos ele para antes de consultar pacotes. O arquivo ambiente.json é opcional e separado dos diagnósticos exportados pelo APK.

- Confira o modelo e a versão observada. Versao_013 identifica a prévia de código 4 e Versao_014 a candidata de código 5. Este pacote não contém APK nem faz atualização.
- O script verifica se a sessão é UID 2000 e se com.android.shell pertence a esse UID no usuário 0. Os dados de pacote são indícios. Para o serviço Shevery ou Shizuku, prevalece a consulta do próprio UID em A02. As permissões de execução do app usam o perfil ativo. Se a resposta não permite distinguir os perfis, o campo fica desconhecido. O modo AppOps pode mudar durante a chamada.
- O campo BYPASS_CONCURRENT_RECORD_AUDIO_RESTRICTION é informativo. Sua ausência isolada não reprova o aparelho.
- Não publique relatórios de teste. O resumo pode conter modelo e versão de software.

## Quando o app for testado

1. Fora da chamada, A04 e A05. Em cada sessão use Histórico → Exportar JSON. Abra o HTML do kit no navegador e selecione os relatórios. O botão de exemplo usa dados fictícios.
2. Com consentimento dos dois participantes, A06 com fala remota e depois A07 na mesma rota. Primeiro Bluetooth e depois alto-falante. Repita separadamente para Teams e Meet. Anote se o interlocutor ainda ouve você. Pare se a comunicação falhar.
3. No A07, de 0 a 5 s diga “azul quarenta”, de 5 a 10 s peça “verde nove” ao interlocutor e de 10 a 15 s digam as frases simultaneamente. Confira as palavras em cada faixa. Se A06 já falha, investigue a trilha remota antes de avaliar concorrência. Se A06 funciona e A07 falha, compare READY, SILENCED e rota por fonte.
4. Prossiga para T01–T04 se os controles passarem. Registre as quatro combinações no CSV. Nem volume, nem contador de amostras, nem sobreposição isolada comprovam vozes distintas.

Os testes desta candidata usaram dados sintéticos no Linux e PowerShell 7. A execução no Windows e a confirmação no aparelho estão pendentes.
