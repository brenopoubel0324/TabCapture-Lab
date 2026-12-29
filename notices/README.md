## Referências e componentes de terceiros

O Gradle Wrapper é distribuído sob a [Apache License 2.0](Apache-2.0.txt), © Gradle, Inc. e colaboradores.
A integração de áudio em Kotlin foi escrita para este experimento com referência ao [AudioPlaybackCapture do scrcpy 5.2](https://github.com/Genymobile/scrcpy/blob/v5.2/server/src/main/java/com/genymobile/scrcpy/audio/AudioPlaybackCapture.java), do projeto Genymobile e colaboradores, sob Apache 2.0. O APK não incorpora o servidor do scrcpy. A implementação usa uma única categoria de áudio por fonte, IPC do Shizuku e análise local de blocos PCM.

As dependências são declaradas no Gradle e mantêm seus termos originais, incluindo [Shizuku API](https://github.com/RikkaApps/Shizuku-API) e AndroidX. Os avisos nesta pasta referem-se aos componentes de terceiros.
