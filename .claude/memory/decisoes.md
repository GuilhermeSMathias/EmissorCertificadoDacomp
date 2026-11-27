# Registro de decisões (ADR resumido)

> Uma entrada por decisão de arquitetura ou processo. Nunca apague entradas: marque como "Substituída por D-xx".

## D-01 — Sem LangChain; usar skills e subagentes nativos do Claude Code (2026-11-19)
- **Contexto:** pensou-se em orquestrar agentes via API com LangChain para acelerar a v2.0.
- **Decisão:** não criar a infraestrutura LangChain. Usar `.claude/skills/` (fluxo) e `.claude/agents/` (especialistas).
- **Motivo:** o monorepo é pequeno (~30 arquivos) e tem um desenvolvedor. LangChain exigiria construir e manter ferramentas próprias (ler, editar e testar arquivos), lidar com custo de API e revisar saídas sem checkpoints. O Claude Code já fornece tudo isso.
- **Revisitar se:** surgir a necessidade de automação sem humano (CI que gera PRs) ou de rodar agentes em massa sobre muitos repositórios.

## D-02 — Validação de dados em Java, não pandas (2026-11-19)
- **Contexto:** pediu-se validação "com pandas" antes de gerar os PDFs.
- **Decisão:** implementar a validação equivalente em Java/Spring, dentro da etapa de pré-visualização (F1).
- **Motivo:** evita uma segunda linguagem, um segundo deploy no Render e um contrato extra entre serviços.

## D-03 — Spec-driven + memória versionada em `.claude/` (2026-11-19)
- **Decisão:** toda feature passa pelo ciclo spec → plano → passos pequenos → revisão → commit. Memória e specs são commitadas no fork. Configurações pessoais ficam em `.claude/settings.local.json` (ignorado via `.git/info/exclude`).

## D-04 — Confirmação do lote por reenvio do CSV, com revalidação no backend (2026-11-19)
- **Contexto:** F1 separou validar de executar; era preciso decidir como a confirmação chega ao backend.
- **Decisão:** `/pre-visualizar-lote` valida sem efeitos; ao confirmar, o frontend reenvia o mesmo CSV para `/emitir-lote`, que valida de novo e pula as linhas com erro.
- **Motivo:** sem estado no servidor (sem token nem cache) e o backend nunca confia na prévia. Detalhes em `specs/F1-validacao-pre-disparo.md`.

## D-05 — Sem branch `v2.0`; features saem de `main` do fork (2026-11-20)
- **Contexto:** o CLAUDE.md pede branches `feature/*` saindo de `v2.0`, mas essa branch nunca foi criada e a F1 saiu de `main`.
- **Decisão:** cada feature sai de `main` do fork depois do merge da anterior (a F2 sai de `main` após o merge da F1).
- **Motivo:** decisão do desenvolvedor; uma única linha de integração basta para um projeto com um desenvolvedor.

## D-06 — Dados da gestão em configuração, frontend com textos fixos (2026-11-26)
- **Contexto:** o CASIS virou DACOMP e passou a atender SI e CDIA; nome, cidade e curso estavam fixos no template e no e-mail (F4).
- **Decisão:** nome, sigla, cidade, fundo e cursos em `certificado.*` (`GestaoProperties`), sobrescrevíveis por variável de ambiente. O frontend mantém textos DACOMP fixos e a lista de cursos duplicada em `frontend/src/cursos.js` (sem endpoint de configuração).
- **Motivo:** troca de gestão sem mexer em Java/HTML no backend; um endpoint de configuração para o frontend não se pagava com dois cursos.
- **Revisitar se:** os cursos mudarem com frequência ou houver mais de uma gestão usando o sistema.

## D-07 — Participante externo marcado no próprio RA (`EXTERNO`), sem campo novo (2026-11-27)
- **Contexto:** a F8 tornou o RA obrigatório, mas palestrantes e alunos de outras instituições não têm RA.
- **Decisão:** o valor `EXTERNO` (sem diferenciar maiúsculas) na célula/campo do RA marca o externo. Sem coluna `Tipo` nem campo novo nos DTOs; no unitário, um checkbox no frontend envia `EXTERNO`. Externo não tem curso (com curso é erro/400). Regra em `RegistroAcademico` (backend) e `registroAcademico.js` (frontend).
- **Motivo:** contrato HTTP e formato do CSV inalterados; a diretoria só aprende uma convenção.
- **Revisitar se:** surgirem outros tipos de participante (ex.: palestrante com texto próprio no certificado) ou na F5, quando o banco puder ter um campo de tipo.

## D-08 — F5 dividida; PostgreSQL no Neon com Flyway, histórico sem bloquear a emissão (2026-11-27)
- **Contexto:** a F5 (banco, eventos, participantes, histórico, emissão pelo banco) não cabia numa spec.
- **Decisão:** dividir em F5a (banco + histórico das emissões, sem mudar a tela), F5b (cadastro de eventos) e F5c (emissão a partir do banco). PostgreSQL no **Neon** (free tier que não expira), schema por **Flyway** com `ddl-auto=validate`, testes com **H2** em modo PostgreSQL (sem Docker) e Docker só para dev local. O banco é obrigatório na inicialização. O Sheets continua, sem importar o histórico antigo. Só SUCESSO grava; evento por nome + data de início, participante pelo e-mail em minúsculas. Falha do banco é logada e não interrompe a emissão. Junto, o RA passou a ter no máximo 10 caracteres em todo o sistema.
- **Motivo:** fatias pequenas e revisáveis; Render Postgres free expira em ~30 dias e Supabase pausa; H2 evita exigir Docker na suíte; a emissão (e-mail real) não pode depender da disponibilidade do banco.
- **Revisitar se:** o banco virar fonte da anti-duplicação ou da emissão (F5c), quando uma falha silenciosa deixa de ser aceitável; ou se as diferenças H2 × PostgreSQL começarem a esconder bugs (aí, Testcontainers).

## D-09 — Claude orquestra; todo passo passa pelo agente `revisor` antes do commit (2026-11-27)
- **Decisão:** a sessão principal delega a implementação (`dev-backend`, `dev-frontend`, `testador`) e chama **sempre** o `revisor` (somente leitura) sobre o diff de cada passo, inclusive frontend e ajustes feitos pela própria sessão. Achados bloqueantes são corrigidos antes do commit; decisões de produto vão ao desenvolvedor; o que fica para depois é registrado na seção 10 da spec.
- **Motivo:** pedido do desenvolvedor; na F5a a revisão por passo pegou problemas reais (RA não normalizado, `maxLength` cortando RA colado, CA9 sem cobertura).
