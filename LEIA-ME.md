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

## Aceite automático + painel do total

- **Aceite automático:** quando você aceita a corrida na 99 (a tela vira "a caminho do
  passageiro"), o app soma a corrida sozinho. Não precisa tocar na bolinha. Se ele não perceber
  em alguma corrida, tocar na bolinha ainda soma.
- **Painel do total (link):** o app envia o resumo (quantas corridas e o valor total) para o
  Firebase, e você vê num link. No app, seção "Link do resumo", preencha o mesmo link do Firebase
  e o código, e salve. Depois abra o painel (uma página hospedada no GitHub Pages, como o mapa) e
  informe o mesmo link e código. O painel mostra hoje e o total de todos os dias.

## Localização e km rodados

No app, seção "Localização e km rodados": permita a localização ("o tempo todo") e ligue.
A cada 1 minuto o app registra onde você está e soma os km rodados. Precisa do "Link do resumo"
preenchido. No painel aparece o mapa com sua posição e o total de km (do dia e geral).

## Aprende sozinho os bairros de destino

Toda corrida que você aceita, o app guarda o bairro de destino e se foi boa ou ruim (sem você
cadastrar nada). Depois de algumas corridas para o mesmo bairro, quando chegar uma oferta para
lá, a bolinha já avisa:
- "Destino X: COSTUMA SER BOM (média R$ 30/h, 5 corridas)"
- "Destino X: COSTUMA SER FRACO (média R$ 18/h, 4 corridas)"
- "Destino X: aprendendo (2 corridas)" — enquanto ainda tem pouco histórico.

Quanto mais você roda, melhor ele fica. Leva uns dias para ter base para a maioria dos bairros.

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
