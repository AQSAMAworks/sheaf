# Produção vetorial, raster e híbrida

## Escolher uma rota real

| Necessidade | Rota |
| --- | --- |
| Símbolo de marca, mascote simples, doodle ou pictograma | SVG com geometria editável |
| Volume sutil e gradiente controlado | SVG com poucos efeitos; confirmar render |
| Metal, textura, vidro complexo ou objeto com material elaborado | Gerador de imagem disponível, ou composição vetorial mais simples explicitada |
| Render fiel a uma composição existente | Gerador com referência de composição e referências de material |
| Usuário pede especificamente imagem gerada | Usar gerador disponível; informar ausência se não houver |

A rota não reduz o [kit completo](delivery.md). Se o principal for raster, desenhe a versão vetorial gráfica complementar e as variantes de uso. Se for plano/vetorial, não acrescente geração de material sem utilidade apenas para preencher uma categoria.

Não instalar serviços, comprar créditos ou supor credenciais. Descubra ferramentas que a sessão já oferece. Um nome de ferramenta visto em outra máquina não é uma capacidade do ambiente atual. Ferramentas de imagem podem ter instruções próprias; siga-as ao gerar/editar.

Analisar uma imagem, escrever SVG em texto, renderizar esse SVG e gerar novos pixels com um modelo de imagem são capacidades distintas. Por exemplo, a documentação do [Claude Fable 5.2](https://platform.claude.com/docs/en/models/fable-5-2/overview), verificada em 2026-11-14, especifica entrada de texto/imagens e saída de texto. Esse modelo pode compor SVG e coordenar ferramentas; geração raster exige um recurso externo disponível na sessão. Não presuma um gerador nativo com base apenas no nome do modelo.

## SVG

- Separe grupos de base, glifo, detalhe e luz quando isso ajudar a editar. Use coordenadas proporcionais e um `viewBox` quadrado no master de app.
- Construa a silhueta em cor sólida antes de material. Um recorte expressivo deve continuar presente quando todos os efeitos forem removidos.
- Gradientes lineares/radiais bastam para muitas referências. Glows, blur e filtros devem reforçar a forma, com uma variante pequena sem efeitos quando necessário.
- Dê região suficiente ao filtro para evitar cortar sombra. Corte apenas quando o bleed fizer parte da direção.
- Para olhos vazados, use máscara ou espaço negativo. Para traço de mão, desenhe irregularidade controlada; não adicione ruído indiscriminado.
- Faça alinhamento óptico. Personagem inclinado, volume lateral e cauda deslocam o peso visual mesmo quando o bounding box está centralizado.
- Não embuta scripts, imagens remotas ou dependências de fontes. Para cor dinâmica, use `currentColor` apenas em SVG integrado ao DOM; SVG em `<img>` não herda a cor do documento pai.
- SVG com `<image>` de bitmap é híbrido, mesmo com extensão `.svg`. Não prometa escalabilidade de vetor puro.
- Na contraparte de um render, preserve assinatura e relações de forma. Reconstrua com paths e primitivas; não faça autotrace cego de reflexos e textura. Identifique a simplificação em vez de prometer reprodução pixel a pixel.

Renderize com ferramentas já presentes no projeto: navegador ou renderizador SVG adequado. Verifique filtros no renderizador usado para os exports. Não confunda o `convert.exe` do Windows com ImageMagick. Se precisar de uma dependência de render, use o gerenciador e as permissões do projeto; consulte a documentação atual em vez de inventar comandos.

Um [Chrome/Chromium em modo headless](https://developer.chrome.com/docs/automation-and-testing/headless) já instalado pode renderizar SVG/HTML para captura sem exibir janela. Use um perfil temporário separado do navegador pessoal, viewport explícito e a opção de fundo transparente quando ela for necessária e suportada. A captura da prancha é um diagnóstico; não a confunda com export do master. Para ICO, use um conversor adequado disponível e inspecione as camadas 16/32/etc.; Pillow é uma opção quando já estiver instalado. Confira o interpretador: modo Python isolado pode ocultar pacotes instalados no ambiente do usuário.

## Raster e prompts

Monte um prompt concreto usando os valores reais do contrato. Cite quais referências guiam composição, material e expressão. Não liste estilos incompatíveis nem peça uma grade quando o objetivo é um único asset.

Estrutura útil:

```text
Crie um único ícone para [produto e benefício], destinado a [uso/plataforma].
Metáfora original: [objeto/silhueta/gesto específico e sua relação com o produto].
Direção: [família do atlas e personalidade].
Geometria: [proporção, recortes, crop intencional, expressão, câmera].
Paleta: base [HEX], símbolo [HEX], acento [HEX]; a marca usa [tokens].
Material e luz: [material], luz [direção/intensidade], sombra [cor/alcance].
Composição: [quadrada/full bleed/isolada], um único foco, detalhe legível em [tamanho].
Referências anexadas: [qual imagem orienta o quê]; crie outra silhueta.
Saída: [formato e fundo real/transparente conforme destino].
Sem cenário de apresentação, telefone, grade, rótulos ou assinatura; [outras exclusões relevantes].
```

Amostras de direção, para adaptar ao contexto:

- **A:** corpo compacto com uma assimetria distintiva, dois recortes expressivos e material suave; brilho de borda discreto, sem transformar os olhos em pontos luminosos indistintos.
- **B:** objeto principal com uma função visível, no máximo poucos materiais; microdetalhes secundários, sem palavras como elemento de reconhecimento.
- **C:** glifo abstrato cuja construção é especificada, contraste alto e gradiente controlado; a geometria deve funcionar também em uma cor.
- **D:** metáfora funcional isolada, perspectiva rasa, volume curto e sombra de contato contida.
- **E:** traço de mão intencional, papel ou base limpa, massa gráfica clara; a textura fica abaixo do contraste do desenho.

Troque adjetivos vagos por construção e comportamento: “massa escura com reflexo inferior do matiz da base”, “metal com faixa larga de reflexão”, “papel com traço contínuo irregular e textura fraca”. Use [o estudo](reference-study.md) para escolher essas pistas. Registre quais imagens foram vistas e quais foram realmente anexadas à ferramenta.

Use as opções reais da ferramenta para transparência e tamanho; o texto do prompt não garante alpha nem dimensões. Se todas as referências tiverem caminho local, passe os caminhos quando a ferramenta aceitar. Não diga que usou uma imagem que não conseguiu anexar ou inspecionar.

## Depois de gerar

Abra o resultado e avalie enquadramento, cores, recortes, olhos e detalhe pequeno. Confirme se existe transparência real, se o fundo esperado está presente e se há halo. Não apague fundo pela cor dos pixels: isso pode remover partes claras do símbolo e destruir bordas translúcidas.

Use edição com referência para correções locais; especifique o que deve permanecer fixo. Uma grade de conceitos é uma prancha de exploração: cada ícone final deve ser exportado individualmente e revisado fora da grade.

Guarde o master original e derive tamanhos de uma fonte suficiente. Não anuncie um upscale como novo detalhe. Uma renderização raster não se transforma em vetor por renomear o arquivo ou colocar os pixels em SVG.

## Construir as variantes

- **Plana/vetor:** retire luz e textura, preserve recortes e compense o peso que dependia de volume. Represente as partes estruturais do objeto; não carregue todo adesivo ou reflexo.
- **Clara/escura:** ajuste base, corpo e detalhes para o destino. Evite inverter cores mecanicamente ou filtrar a imagem pronta. Derive da mesma fonte gráfica; para material, use edição/geração com referência quando necessária.
- **Monocromática:** uma silhueta preenchida de uma tinta, com transparência e espaços negativos. Não é uma cópia em escala de cinza com fundo cinza.
- **Pequena:** reveja no pixel final. Reduza repetições, abra furos e ajuste espessura. A versão gráfica costuma ser mais eficaz que um objeto complexo encolhido.

Mantenha uma fonte canônica e registre exceções intencionais. Veja raster e SVG lado a lado. Se a variante mudou o rosto, o gesto ou o contorno distintivo, corrija essa deriva.
