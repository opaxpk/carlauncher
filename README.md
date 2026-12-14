# Carlauncher

Launcher Android para o rádio da Mercedes A180d (modelo 8227L, Android 10).

- **Painel do carro:** velocidade, rotações, piscas, portas e quilómetros. Por agora em modo de demonstração, até descobrirmos como ler os dados CAN do rádio (ver Definições > Dados do carro e Diagnóstico).
- **Música por Bluetooth:** mostra o que o iPhone está a tocar e tem botões de anterior, −15 s, tocar/pausar, +15 s e seguinte (para podcasts).
- **CarPlay (experimental):** atalho para a app de CarPlay do rádio (ZLink, Autokit, etc.) e uma barra flutuante com os dados do carro por cima.
- **Apps:** gaveta com todas as apps do rádio.

## Instalar no rádio

1. No browser do rádio abre:
   **https://github.com/opaxpk/carlauncher/releases/download/latest/carlauncher.apk**
2. Instala o ficheiro (pode ser preciso permitir "fontes desconhecidas").
3. Carrega no botão de início e escolhe **Carlauncher** como ecrã principal ("Sempre").
4. Em **Definições** dentro do launcher: dá acesso às notificações (música) e permissão para mostrar por cima (barra do CarPlay).

Cada alteração enviada para `main` compila um APK novo e substitui o do link acima.

## Notas

- `app/carlauncher.jks` é uma chave de assinatura fixa, para o rádio aceitar atualizações por cima. Não protege nada sensível.
- `targetSdk` está em 29 (Android 10) de propósito.
