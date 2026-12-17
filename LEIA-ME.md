# Corrida Verde

App Android simples: lê a corrida da 99 e mostra uma bolinha **verde** (boa) ou **vermelha** (ruim),
pelo valor por hora. **Não aceita corridas e não toca na tela**: só lê e mostra.

## Gerar o APK no GitHub (grátis)

1. Crie um repositório novo (ex. `corrida-verde`), Public, com README.
2. Em **Add file > Upload files**, arraste **tudo que está dentro da pasta CorridaVerde**
   (as pastas `.github`, `app`, `gradle` e os arquivos soltos). Commit.
3. Aba **Actions**: espere "Gerar APK" ficar verde (5–10 min).
4. Aba **Releases**: baixe o **CorridaVerde.apk** e instale no celular.

Para atualizar depois: suba os arquivos de novo por cima e baixe o APK novo.
O app é assinado com chave fixa, então instala por cima sem desinstalar.

## Instalar e ligar

1. Instale o APK. O Play Protect pode pedir para ser desligado na hora (desligue, instale,
   ligue de novo). Se bloquear por "configurações restritas", vá em
   *Configurações > Apps > Corrida Verde > ⋮ > Permitir configurações restritas*.
2. Abra o app, toque em **"Ativar o leitor"** e ligue o Corrida Verde na **Acessibilidade**.
3. Em *Configurações > Apps > Corrida Verde > Bateria*, escolha **"Sem restrições"**
   (importante, senão o Android desliga o leitor).

## O selo na tela

Enquanto a 99 está aberta, aparece um selo no alto:

- **Cinza "procurando corrida…"** — o leitor está vivo e lendo. Mostra quantas linhas e quantos
  valores R$ ele leu, para você ver que está funcionando.
- **Verde (BOA)** — a corrida paga a meta por hora ou mais.
- **Vermelho (RUIM)** — paga menos que a meta.
- **"A 99 está bloqueando a leitura desta tela"** — a 99 não deixa ler aquela tela (proteção dela).

Se o selo **não aparecer de jeito nenhum** na 99: o leitor foi desligado (veja a bateria) ou
precisa ser reativado na Acessibilidade.

## Ajuste

No app dá para mudar o valor por hora que separa o verde do vermelho (padrão R$ 20/h).
A conta usa o valor da corrida, os km e os minutos que a 99 mostra. Nas corridas "Negocia",
ele usa o valor do botão "Aceitar por R$...", não os botões de contraproposta.
