# Atlas visual

Este atlas sintetiza as referências escolhidas pelo usuário: 29 imagens, 26 arquivos únicos. Os valores abaixo são pontos de partida visuais estimados, não medidas extraídas nem regras de plataforma. O objetivo é preservar a linguagem e criar outra identidade para cada produto.

Leia também [o estudo individual dos 26 arquivos](reference-study.md): construção, comportamento de luz e transformação em versões plana, monocromática e pequena. Use o atlas para escolher a direção e o estudo para verificar decisões concretas.

## Invariantes que interessam

- Uma massa principal forte, contraste local claro e pouca informação competindo pela atenção.
- Curvas controladas, grandes áreas de cor e detalhes expressivos; o acabamento pode ser plano, desenhado ou material.
- Em muitos exemplos, o símbolo ocupa aproximadamente 60–75% da largura do tile. Crop nas bordas é um recurso deliberado de escala, não um erro a aplicar a todo ícone.
- Os tiles de apresentação têm cantos muito arredondados, aproximadamente 22–25% do lado. Um `rect` arredondado é uma aproximação, não uma superelipse nem a máscara oficial de qualquer sistema.
- Há base neutra ou uma cor dominante, símbolo claro/escuro e um acento. Gradientes multicolor aparecem em algumas marcas abstratas, não em todos os mascotes.
- A iluminação tende a vir de cima/esquerda. Materiais claros recebem luz suave; escuros, um contorno luminoso discreto. Sombras podem ser tingidas pela base e não devem sujar a silhueta.
- Quase nenhum exemplo precisa de texto para ser reconhecido. Nas referências de vinil/geladeira, palavras e adesivos funcionam como detalhe de grande formato, mas perdem leitura na redução.
- O fundo preto das pranchas não faz parte do asset. O grid de construção é processo; não deve permanecer sobre a arte entregue.
- O acabamento varia: há símbolo plano sobre base material, sticker de contorno, vidro, metal, papel e massa escura. Consistência não exige aplicar 3D a tudo.

## A. Mascote de silhueta com material suave

**Referências locais:** r04, r08, r12–r19; r11 reúne vários exemplos.

Um corpo/blob reconhecível, frequentemente com dois olhos grandes. A expressão nasce da direção do olhar, da inclinação e de olhos ovais, semicerrados ou fechados. Boca e acessórios são opcionais. A gota azul e a estrela lilás trabalham translucidez e brilho suave; os mascotes pretos usam massa sólida e contraste com a base.

**Quando favorece:** produtos acolhedores, companheiros, comunidades, criatividade e ferramentas com personalidade. O mascote precisa representar algo da proposta; não adicionar olhos a qualquer símbolo automaticamente.

**Construção:** estabeleça silhueta → olhos/recortes → volume discreto. Use poucos grupos de formas. Preserve uma assimetria expressiva sem destruir o equilíbrio. Um rosto legível e um contorno próprio valem mais que excesso de brilho.

**Desvios a evitar:** copiar o gato/coelho específico; grandes olhos sem relação com a marca; transformar todo produto em personagem infantil; glow que apaga bordas.

## B. Objeto personificado e acabamento físico

**Referências locais:** r06, r07, r10, r20 e r29.

Geladeiras, um pequeno monitor e um disco de vinil usam volume curto, superfícies físicas, recortes e detalhes de personalidade. Há metal, plástico, papel, vidro e adesivos. O vinil aposta mais em material; a geladeira alia função e rosto.

**Quando favorece:** existe um objeto ou ritual muito associado ao benefício do produto. O objeto deve continuar claro sem ler sua etiqueta.

**Construção:** grande estrutura → um componente funcional reconhecível → um detalhe distintivo. Limite a quantidade de materiais. Simplifique pequenos adesivos e gravuras na versão reduzida. Superfícies complexas podem justificar geração raster.

**Desvios a evitar:** uma cena inteira dentro do tile; texto minúsculo como identidade; metal excessivamente especular; perspectiva profunda que vira miniatura de produto.

## C. Marca abstrata com contraste e gradiente

**Referências locais:** r05, r21, r28; r28 é um pictograma de corrida sobre oliva.

Um glifo simples, monograma ou gesto visual sobre base controlada. Alguns exemplos usam gradiente espectral e acabamento chanfrado; outros, marca branca ou azul sobre campo quase neutro. A referência de corrida usa um traço de movimento para comunicar energia.

**Quando favorece:** identidade existente forte, produto mais sóbrio, ideia de movimento, conexão ou transformação. A abstração precisa de uma lógica ligada à proposta.

**Construção:** desenhe primeiro em uma cor. Dê personalidade à geometria/ao espaço negativo. Acrescente gradiente ou relevo apenas depois que a silhueta funcionar.

**Desvios a evitar:** raio genérico, letra aleatória ou pétala decorativa sem significado; usar gradiente arco-íris para substituir desenho; inventar um monograma que reproduz marca alheia.

## D. Símbolo utilitário com profundidade curta

**Referências locais:** r03, r09 e r23.

Cadeado, alto-falante, cartão, toggle, terminal e camadas usam metáforas reconhecíveis. O terminal é quase plano; as camadas e o alto-falante têm volume e translucidez. Uma base escura pode ter um contorno muito sutil.

**Quando favorece:** utilitários e funções onde reconhecimento imediato pesa mais que personalidade de personagem.

**Construção:** uma metáfora central, perspectiva frontal ou rasa, material consistente e sombra de contato curta. Em uma família, repita câmera e intensidade de luz.

**Desvios a evitar:** cada item com um render diferente; pequenos símbolos empilhados; rim/brilho tão fraco que a borda desaparece no fundo real.

## E. Desenho de mão, papel e mascote gráfico

**Referências locais:** r01, r02 e o personagem em papel de r04.

O fantasma em uma janela usa traço preto ligeiramente irregular, papel creme e grade discreta. O blob preto sobre branco usa olhos deslocados e um crop grande. A personalidade vem do desenho, não de um render 3D elaborado.

**Quando favorece:** notas, escrita, criação, ferramentas pessoais e marcas com voz descontraída. Também pode fornecer um contraste amigável a um produto técnico.

**Construção:** silhueta forte, irregularidade intencional, traço espesso e contido. Papel/grade entram em baixa intensidade; na redução, retenha sobretudo o personagem.

**Desvios a evitar:** ruído aleatório para simular autoria; irregularidade que compromete leitura; copiar o personagem exato; grade mais contrastante que o símbolo.

## Escolher e adaptar

| Sinal do produto | Decisão útil |
| --- | --- |
| Identidade sóbria, sem mascote | Começar por C ou D; personalidade na geometria |
| Relação acolhedora e recorrente | Considerar A ou E com metáfora própria |
| Objeto físico explica o benefício | Considerar B com uma variante simplificada |
| Design system geométrico | Preservar cortes e ângulos no glifo; separar a máscara externa |
| Marca orgânica ou expressiva | Formas mais macias, assimetria controlada e olhos se fizer sentido |
| Paleta limitada ou acessibilidade exigente | Reduzir camadas e efeitos; validar no fundo real |
| Ícones de navegação pequenos | Derivar um pictograma simples da identidade; não miniaturizar um launcher complexo |

Essas relações são hipóteses, não categorias obrigatórias. Tema, proposta e preferências explícitas podem apontar para outra direção.

## Acervo opcional

O pacote privado pode incluir `images/index.json`, com IDs r01–r29, nomes originais, hashes e aliases de duplicatas; as cópias são preservadas sem alteração. r24=r03, r25=r04 e r27=r05. r26 mostra uma malha de construção.

As duas folhas de visão geral mantêm a ordem original. Abra as imagens individuais ao avaliar material e detalhe. A distribuição npm não inclui as imagens fornecidas pelo usuário; a ausência desse acervo não impede usar a skill com referências próprias.
