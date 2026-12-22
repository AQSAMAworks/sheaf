# Kit completo, destinos e handoff

## O que significa entrega completa

Para um novo ícone, o núcleo abaixo é o padrão. Só use modo targeted quando o usuário restringir explicitamente a entrega; registre o trecho do pedido. Um ajuste pontual não exige refazer toda a identidade. Falta de ferramenta é uma pendência, não uma autorização para chamar uma imagem de kit completo.

| Parte | Arquivos ou resultado exigido |
| --- | --- |
| Exploração | Três propostas desenhadas e salvas individualmente; prancha PNG comparativa; recomendação com motivo |
| Principal | Fonte master SVG ou original raster preservado; PNGs quadrados opacos em 1024 e 512 px |
| Vetorial/plana | SVG realmente editável, sem bitmap embutido; mesma assinatura da proposta escolhida |
| Clara | SVG e PNG 512, ajustados para uma aplicação clara |
| Escura | SVG e PNG 512, ajustados para uma aplicação escura |
| Monocromática | SVG de uma cor sobre transparência, mantendo os recortes essenciais |
| Pequena/favicon | SVG simplificado e PNGs nativos de 16 e 32 px, revisados nesses tamanhos |
| Revisão | Prancha PNG final e HTML offline, com variantes e tamanhos de uso em fundos claro/escuro/quadriculado |
| Registro | icon-spec.json, delivery.json, instruções curtas de uso e prompts finais quando houver geração |
| Empacotamento | Pasta organizada e ZIP com caminhos relativos; sem dependências, perfis de navegador ou acervo privado de referências |

Se o principal já for plano, o mesmo SVG pode assumir master, primary e flat; não duplique arquivos idênticos para aumentar a contagem. Clara e escura devem ser aplicações reais e distintas. Uma prancha pode reunir comparação e entrega final se mostrar ambas com clareza.

Uma nova marca pede três conceitos com diferenças de metáfora, contorno ou construção. Uma marca aprovada pede três aplicações/tratamentos do símbolo canônico, respeitando o manual. Uma direção escolhida pelo usuário pode ter três aplicações dessa direção. Nomes de ideias não substituem os desenhos.

## Conceito, variante, formato e tamanho

| Termo | Exemplo | O que não conta |
| --- | --- | --- |
| Conceito | C de contas, arco de oração e cruz em espaço negativo | três nomes sem desenho; o mesmo glifo em três cores |
| Variante | material, plana, noturna, monocromática, pequena | o mesmo render apenas redimensionado |
| Formato | SVG editável e PNG renderizado | um PNG dentro de SVG vendido como vetor |
| Tamanho | 1024, 512 e 32 px do mesmo asset | chamar essas resoluções de três propostas |

Para um principal raster, desenhe a contraparte SVG gráfica: preserve contorno geral, proporções, recortes e metáfora, simplificando reflexão e textura. Identifique-a como interpretação gráfica da mesma identidade, sem prometer equivalência pixel a pixel. Se outra construção mudar o significado, compare-a como outro conceito.

## Organização sugerida

~~~text
produto-icon-v1/
  concepts/             fontes individuais e comparison.png
  master/               fonte vetorial e/ou original raster preservado
  variants/             flat.svg, light.svg/png, dark.svg/png, monochrome.svg
  exports/              app-icon-1024.png, app-icon-512.png, favicon.svg/png
  review/               preview.png, preview.html e registros de inspeção
  icon-spec.json
  delivery.json
  USO.md
~~~

Os nomes podem seguir o projeto. O inventário aponta para arquivos reais por caminhos relativos. Registre o caminho do ZIP em `package`, finalize o inventário e só então gere o ZIP, incluindo `delivery.json` e os arquivos registrados, excluindo o próprio ZIP do conteúdo. Se alterar qualquer arquivo depois, regenere o ZIP antes de conferir. Integração e publicação são ações separadas; execute quando fizerem parte do pedido.

## Inventário verificável

Crie delivery.json antes de produzir e atualize-o conforme os arquivos ficam prontos. Cada asset tem path, roles e, para PNG, size. Papéis do núcleo: master, primary, flat, light, dark, monochrome, small, comparison, preview, preview-html, spec e usage. Outros papéis podem registrar exports de plataforma.

~~~json
{
  "version": 1,
  "mode": "complete",
  "identity": "new",
  "package": "produto-icon-v1.zip",
  "concepts": [
    {"id": "a", "file": "concepts/a.svg", "difference": "metáfora A"},
    {"id": "b", "file": "concepts/b.svg", "difference": "metáfora B"},
    {"id": "c", "file": "concepts/c.svg", "difference": "metáfora C"}
  ],
  "assets": [
    {"path": "master/icon.svg", "roles": ["master", "primary", "flat"]},
    {"path": "exports/app-icon-1024.png", "roles": ["primary"], "size": [1024, 1024]}
  ],
  "visualReview": {"status": "pending", "files": [], "sizes": [], "notes": []}
}
~~~

Esse exemplo é um plano inicial incompleto. Preencha as variantes e a revisão. Para targeted, acrescente request com a instrução explícita que restringiu o kit. Mantenha os conceitos como new para marca nova, existing para aplicações de marca aprovada ou chosen para aplicações de uma direção já escolhida.

Execute antes de concluir:

~~~text
python "<pasta-da-skill>/scripts/check_delivery.py" "<pasta-do-kit>/delivery.json"
~~~

O checker verifica presença, formatos básicos, dimensões e pixels de opacidade PNG, arquivos distintos para as alternativas e cobertura do núcleo. A decodificação de pixels se concentra em primary/light/dark PNG: todos devem ser opacos; o favicon pode ter transparência. Na monocromia, use uma única tinta inline (cor ou currentColor), opacidade 1, sem gradientes/filtros/CSS externo; preto e branco usados apenas dentro de máscaras não são tintas visíveis. A estrutura não prova que a composição preserva a identidade: é preciso abrir os renders.

O ZIP é conferido contra os arquivos registrados, inclusive `delivery.json`: ausências e cópias desatualizadas falham. Caminhos absolutos, `..`, dependências, perfis de navegador e a pasta privada `references/images` são rejeitados. Uma pasta externa envolvendo o kit dentro do ZIP é permitida. Sem Python, confira manualmente os mesmos itens e registre a limitação.

## Destinos adicionais

O núcleo não substitui os arquivos de plataforma. Use [geometria, escala e destinos](geometry-and-platforms.md) para distinguir requisitos, convenções e heurísticas. Confira a documentação oficial atual ao integrar.

| Destino identificado | Acrescentar conforme o pipeline |
| --- | --- |
| Web | links do projeto; ICO 16/32/48 quando necessário e houver conversor |
| PWA | manifesto mesclado, tamanhos do projeto, purpose correto e maskable separado quando a composição exigir |
| Android | foreground/background adaptativos separados, monocromia temática, zona segura e asset de loja |
| Apple | camadas e aparências do pipeline escolhido; revisão no Icon Composer ou ferramenta nativa quando disponível |
| Feature/mascote/UI | transparência, tamanho CSS real e semântica do componente, sem aplicar base de launcher a todo botão |

Não entregue um PNG achatado como camadas editáveis. Para maskable web, a zona segura é um círculo de raio 40% do menor lado: uma caixa de 80% não protege os cantos. Evite pré-recortar masters onde o sistema aplica a máscara. Confira opacidade nos pixels. Não declare teste nativo se só simulou a máscara no navegador.

## Revisão e resumo final

Compare variantes, vetor e material lado a lado. Examine pequenas a 100% e nos fundos reais. O helper icon_preview.py gera HTML autossuficiente para SVG/PNG; raster ampliado tem indicação upscaled. Use `--compact` para três fundos lado a lado e passe um representante por variante, evitando repetir 1024 e 512 da mesma arte. A ordem dos argumentos é preservada; em diretórios, a ordem é alfabética. Para SVG com currentColor, o preview escuro define a cor da raiz como quase branca numa cópia de apresentação, indicada no card; o asset original permanece intacto. Os PNGs pequenos nativos ainda precisam de inspeção própria. ICO exige inspeção de suas camadas.

Capture HTML em PNG quando o agente só puder ver imagens. Capture a altura total ou divida a página em pranchas, sem cortar variantes abaixo da viewport. A captura do helper pode ser o próprio asset de papel `preview` se mostrar todo o conjunto exigido; não é obrigatório um terceiro PNG com papel preview-capture.

Mostre comparação, recomendação e prancha final. Informe caminhos absolutos da pasta e do ZIP, arquivos principais, variantes/formatos e a relação com tokens e referências. Liste os tamanhos/fundos vistos e eventuais pendências. A aparência da imagem principal não substitui a conferência do kit.
