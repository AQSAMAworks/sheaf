# Geometria, escala e destinos

Verificação das fontes: **2026-11-14**. Consulte novamente ao exportar para outro SDK ou destino.
Leia junto de [delivery.md](delivery.md) e registre decisões em [icon-spec.md](icon-spec.md).

## Como interpretar as regras

- **Requisito do destino:** dimensão, estrutura ou comportamento documentado pela plataforma.
- **Convenção de família:** métrica de um design system; vale para aquela família.
- **Heurística proposta:** ponto de partida desta referência, sujeito a revisão visual.
- Um padrão frequente não constitui uma norma universal de iconografia.
- Preserve os tokens e a linguagem do produto antes de adotar métricas de outra família.

## Função antes da grade

| Função | Critério principal | Construção apropriada |
| --- | --- | --- |
| Ícone UI | reconhecer ação/estado no componente | poucos detalhes, peso e alinhamento coerentes |
| Pictograma ilustrativo | comunicar conceito em área maior | grade própria e mais detalhe quando legível |
| Launcher/app icon | identificar o produto no sistema | marca, silhueta, camadas e máscara do destino |
| Favicon | identificar uma aba em poucos pixels | variante simplificada, contraste e recortes abertos |
| Ícone de loja | identificar o produto na listagem | arquivo específico da loja |

A IBM distingue UI icons, app icons e pictograms em seu
[panorama oficial](https://www.ibm.com/design/language/iconography/overview/).
Não reduza automaticamente um pictograma ilustrativo a botão de 16 px.
Não aplique brilho, base de launcher ou sombra de apresentação a todo símbolo UI.
Material é uma linguagem de design possível; não determina o estilo de todo app.

## Unidades e medidas

- `px` de um PNG é pixel do arquivo; não informa sozinho seu tamanho visual.
- `px` CSS é unidade de layout; a rasterização depende da densidade e do zoom.
- `dp` Android e `pt` Apple são unidades lógicas de suas plataformas, não pixels de exportação.
- Unidades do `viewBox` SVG só equivalem a pixels quando escala e renderização assim as mapeiam.
- Registre canvas, tamanho exibido, densidade e espessura separadamente.
- Exemplo calculado: 108 dp em densidade 3× corresponde a 324 px de raster.
- Não escreva “108 dpi”: DPI expressa densidade, não largura nem altura.

## Grades, keylines e espaço interno

**Heurística proposta:** use uma grade quadrada por tamanho de uso e guias centrais.
Defina keylines para círculo, quadrado e retângulos vertical/horizontal da família.
Essas guias equilibram a massa percebida; não obrigam silhuetas diferentes a ocupar a mesma caixa.
Um círculo pode precisar de diâmetro maior que o lado de um quadrado para parecer equivalente.

Separe quatro medidas no contrato:

1. Canvas: área total do asset.
2. Área viva: região prevista para o símbolo.
3. Padding interno: reserva entre símbolo e borda do canvas.
4. Espaço externo: distância até texto, borda do componente ou outro ícone.

Padding do desenho não substitui padding do botão nem dimensão da área clicável.
Zona segura de máscara também não é sinônimo de área viva de um pictograma.

**Exemplo de família, não padrão obrigatório:** a IBM usa grade UI de 32 × 32 px,
com 2 px de padding e ajustes de forma. Recomenda encaixar elementos na grade e
evitar coordenadas decimais arbitrárias; exceções de ocupação atendem peso ou significado.
[IBM: construção dos UI icons](https://www.ibm.com/design/language/iconography/ui-icons/design/).

## Tamanhos UI de 16, 20, 24 e 32

As métricas abaixo pertencem à família IBM. São referência concreta, não requisitos de launcher.
[IBM: tamanhos e uso](https://www.ibm.com/design/language/iconography/ui-icons/usage/).

| Canvas (px) | Traço (px) | Padding por lado (px) | Área viva (px) |
| --- | --- | --- | --- |
| 16 × 16 | 1 | 1 | 14 × 14 |
| 20 × 20 | 1,25 | 1,25 | 17,5 × 17,5 |
| 24 × 24 | 1,5 | 1,5 | 21 × 21 |
| 32 × 32 | 2 | 2 | 28 × 28 |

**Heurísticas propostas para outra família:**

- 16: priorize silhueta e um recorte importante; elimine decoração que vire ruído.
- 20: confira equilíbrio junto ao texto e separação dos detalhes internos.
- 24: estabeleça o exemplar de referência se esse for o tamanho dominante do produto.
- 32: permita detalhe adicional somente se preservar parentesco com os menores.
- Use as espessuras existentes do produto; não imponha 2 px em todos os tamanhos.
- Compare a redução proporcional com uma variante redesenhada antes de decidir.

## Pixel alignment, traço e alinhamento óptico

**Heurísticas de rasterização:** examine bordas resultantes, não apenas coordenadas dos nós.
Em escala 1 unidade = 1 pixel físico, um traço centralizado de 1 px sobre `x=4.5`
tem bordas em 4 e 5; um traço de 2 px sobre `x=4` tem bordas em 3 e 5.
Isso favorece segmentos ortogonais nítidos; não torna curvas e diagonais livres de antialiasing.
Escala CSS, transformações e densidades fracionárias podem desfazer esse encaixe.
Não arredonde todos os nós de uma curva indiscriminadamente.

**Heurísticas ópticas:**

- Comece pelo centro geométrico; depois compare massa visual com os ícones vizinhos.
- Setas, triângulos e formas assimétricas podem exigir pequeno deslocamento.
- Curvas podem ultrapassar discretamente uma guia para parecer alinhadas a segmentos retos.
- Ajuste pontas, junções e curvas quando parecerem mais pesadas que as hastes.
- Preserve linguagem de terminais, raios e junções da família.
- Registre a correção observada; não transforme um deslocamento de exemplo em token universal.

Espaço negativo faz parte do desenho: avalie furos, intervalos, olhos e recortes no tamanho final.
Como teste inicial heurístico, procure pelo menos uma faixa visível de fundo nos recortes essenciais.
Não há mínimo universal de 1 ou 2 px: contraste, forma e rasterização mudam o resultado.
Se duas partes se fundirem, amplie o intervalo, reduza detalhe ou altere o peso.
Revise a 100% de escala e nos fundos reais; zoom ampliado serve para diagnóstico.

## Apple: iOS, iPadOS e macOS atuais

**Especificação atual:** layout quadrado de **1024 × 1024 px**, em camadas;
o sistema aplica a máscara com cantos arredondados nessas três plataformas.
Forneça camadas sem máscara prévia; não desenhe uma squircle de exportação por conta própria.
[Apple HIG: app icons](https://developer.apple.com/design/human-interface-guidelines/app-icons).

No fluxo atual, crie os elementos de primeiro plano e componha-os no **Icon Composer**.
Prefira vetores; para arte raster, a HIG recomenda PNG. Fundo importado deve ser opaco
e preencher o canvas; primeiro plano pode usar transparência.
Confira posicionamento, materiais e aparências default, dark, clear e tinted na ferramenta.
[Apple HIG: camadas](https://developer.apple.com/design/human-interface-guidelines/app-icons).

O Icon Composer integra o formato em camadas ao Xcode e também exporta uma versão achatada
para marketing. Essa imagem não substitui automaticamente o asset em camadas do aplicativo.
[Icon Composer](https://developer.apple.com/icon-composer/).

O App Store Connect documenta tanto Icon Composer quanto catálogo de assets.
Determine o pipeline e as versões alvo antes de prometer uma lista de PNGs ou `.icns`.
Não reutilize tabelas antigas de iPhone ou margens antigas de macOS como regra atual.
[Apple: adicionar app icon](https://developer.apple.com/help/app-store-connect/manage-app-information/add-an-app-icon).

## Android: launcher adaptativo

**Requisitos:** foreground e background separados, cada camada em **108 × 108 dp**;
vetores ou bitmaps são aceitos. A documentação orienta logo entre **48 × 48 dp** e
**66 × 66 dp** e reserva os **18 dp externos de cada lado** para máscara e efeitos.
Esses 18 dp não definem a zona segura de 66 dp: 108 − 2 × 18 = 72 dp.
[Android: adaptive icons](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive).

Proteja a identidade no **círculo central de diâmetro 66 dp**; uma caixa de 66 × 66 dp
não garante seus cantos dentro do círculo. Não aplique máscara nem sombra externa às camadas.
Inclua camada `monochrome` autoral para controlar a representação temática.
[Android: especificação](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive).

Ressalva de fonte: o [codelab](https://developer.android.com/codelabs/basic-android-kotlin-compose-training-change-app-icon)
descreve o círculo mas escreve “66 dpi”; use **dp**, coerente com a especificação principal.
Teste máscaras e efeitos no launcher; não confunda esse formato com PNG de loja.

## Google Play: asset da listagem

**Requisitos publicados:** **512 × 512 px**, PNG de **32 bits**, sRGB, máximo **1024 KB**,
quadrado completo, sem arredondar cantos ou acrescentar sombra externa.
A loja aplica máscara e sombra. Luz e sombra dentro da ilustração são permitidas.
As keylines são guias; a marca não precisa ser esticada até as bordas.
Fundo sem transparência é recomendação da página, não proibição universal inferida do formato.
[Google Play: especificações](https://developer.android.com/distribute/google-play/resources/icon-design-specifications).

## Web: PWA maskable e favicon

Para `purpose: "maskable"`, a zona segura é um **círculo central de raio 40% do menor lado**.
Em asset quadrado, diâmetro = 80%; cantos de um quadrado de 80% ficam fora dessa garantia.
Exemplo calculado em 512 px: centro (256, 256), raio 204,8 px.
O restante pode ser recortado. Transparência pode receber fundo escolhido pelo navegador;
prefira fundo opaco até as bordas. A especificação consultada é um **Working Draft**.
[W3C: máscaras e zona segura](https://www.w3.org/TR/appmanifest/#icon-masks).

Declare o propósito correto no manifesto e confira a área mínima no DevTools.
Uma variante `any` pode ter composição diferente da `maskable`; não marque ambas por hábito.
[web.dev: maskable](https://web.dev/articles/maskable-icon).

Para favicon, HTML oferece `rel="icon"`, `type` e `sizes`; `any` indica recurso escalável.
O navegador seleciona conforme contexto e suporte. Não há um único pacote de tamanhos obrigatório.
[WHATWG: rel icon](https://html.spec.whatwg.org/multipage/links.html#rel-icon).
**Heurística:** revise explicitamente em 16 e 32 px; use variante simples quando necessário.
SVG, PNG e ICO dependem dos navegadores alvo e das convenções do projeto.
Não confunda favicon de aba, ícone instalado do manifesto e imagem de apresentação.

## Registro mínimo de revisão

Registre função, unidades, canvas, tamanho exibido, traço, padding e correções ópticas.
Liste máscaras, aparências, fundos e densidades efetivamente inspecionados.
Separe conformidade estrutural de aprovação visual; uma não comprova a outra.
Se a ferramenta nativa não estiver disponível, declare a validação de plataforma pendente.
