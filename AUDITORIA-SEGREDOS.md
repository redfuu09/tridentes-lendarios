# Auditoria de segredos — tridentes-lendarios

Data: 2026-12-19. Escopo: todos os arquivos texto deste pacote `repo/` (51 fontes + documentos gerados).

Padrões procurados: chaves/tokens/senhas atribuídos, tokens GitHub (`ghp_`, `github_pat_`), chaves `sk-`, chaves privadas PEM e `Bearer` longo.

Resultado: **LIMPA — nenhum padrão encontrado**.

Observação: jars históricos e PNGs não entraram neste pacote (binários, inventariados em `inventario.csv`); a auditoria cobre só o texto que seria enviado ao GitHub.
