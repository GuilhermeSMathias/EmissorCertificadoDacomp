# Roadmap v2.0 — progresso

Status: `backlog` → `spec` (rascunho) → `aprovada` → `em andamento` → `concluída`
Atualize esta tabela sempre que uma spec mudar de status.

| ID | Feature | Depende de | Status | Spec |
|---|---|---|---|---|
| F1 | Etapa de validação antes do disparo: pré-visualização do lote e validação de dados em Java (duplicados, e-mails, vazios, horas), com confirmação explícita antes de gerar PDFs e enviar e-mails | — | concluída | [F1-validacao-pre-disparo.md](../specs/F1-validacao-pre-disparo.md) |
| F2 | Planilha com horas por participante (lote com cargas horárias diferentes) | F1 | concluída | [F2-horas-por-participante.md](../specs/F2-horas-por-participante.md) |
| F3 | Eventos longos: data de início e fim | — | concluída | [F3-eventos-longos.md](../specs/F3-eventos-longos.md) |
| F4 | Gestão configurável (nome, sigla, cidade, fundo, cursos) e curso por participante na planilha | F2 | concluída | [F4-gestao-configuravel-e-curso.md](../specs/F4-gestao-configuravel-e-curso.md) |
| F5a | Banco de dados (PostgreSQL no Neon, JPA, Flyway) e histórico: toda emissão SUCESSO grava evento, participante e participação; sem mudança na tela | F1 | concluída | [F5a-historico-no-banco.md](../specs/F5a-historico-no-banco.md) |
| F5b | Cadastro de eventos pela tela (criar, listar, editar), endpoints protegidos por `X-API-KEY` | F5a | backlog | — |
| F5c | Emissão a partir do banco: escolher evento cadastrado e emitir para os participantes dele; ativar `FonteDadosBancoStrategy` | F5b | backlog | — |
| F6 | Check-in via QR Code com painel de aprovação e emissão em massa | F5a, F5b | backlog | — |
| F7 | Qualidade e segurança: testes com mocks, validação de DTOs, tratamento de erros, autenticação | contínuo | backlog | — |
| F8 | RA obrigatório: RA vazio vira ERRO no lote (hoje é AVISO, regra da F1) e o backend passa a exigir RA no unitário (hoje só o frontend exige); externos por RA = `EXTERNO` | F4 | concluída | [F8-ra-obrigatorio.md](../specs/F8-ra-obrigatorio.md) |

## Ordem sugerida
F1 → F2 → F4 → F3 → F7 (em paralelo, em pequenas fatias) → F5a → F5b → F5c → F6

## Pontos em aberto (resolver na spec, perguntando ao dono do projeto)
- ~~**F4:** "modelo de certificado"~~: resolvido em 2026-11-26 (gestão configurável + curso por linha; veja a spec).
- ~~**F3:** período no certificado, carga total, semestre do Drive~~: resolvido em 2026-11-27 (veja a spec).
- ~~**F8:** N/A no Sheets, trecho condicional do RA, externos~~: resolvido em 2026-11-27 (veja a spec).
- ~~**F5:** hospedagem do PostgreSQL e migração~~: resolvido em 2026-11-27 (Neon, Flyway + H2; F5 dividida em F5a/F5b/F5c, veja a spec da F5a).

## Backlog da F7 (fatias pequenas)
Vindos do `/revisar` da F4 (2026-11-26), nenhum bloqueante:
- [ ] `certificado_evento.html`: trocar `th:if="${ra}"` por `th:if="${ra != null}"` (o Thymeleaf trata "false", "off" e "no" como falso). Continua valendo depois da F8: o trecho agora fica dentro de `th:unless="${externo}"` e o `ra` nunca recebe "EXTERNO", mas um RA literal "false"/"off"/"no" ainda some.
- [ ] `GestaoProperties`: `@Validated` + `@NotBlank` em nome, sigla, cidade e imagem, para o backend não subir com configuração incompleta (hoje sairia "promovida pelo null (null)").
- [ ] `InterpretadorCurso`: recusar na inicialização um apelido repetido em dois cursos (hoje o último vence sem aviso).
- [ ] `LinhaCsv`: o construtor de 5 argumentos só existe para testes antigos; migrar os testes e removê-lo.

Vindo da F3 (P4, 2026-11-27):
- [ ] `certificado_evento.html`: concordância em "participou da <evento>, promovida pelo …, **realizado** em …" ("promovida" no feminino, "realizado" no masculino). Texto final a decidir com o desenvolvedor.

Vindos do `/revisar` da F3 (2026-11-27), nenhum bloqueante:
- [ ] Mensagem de data ausente: o backend diz "A data de realização é obrigatória." (`ValidadorParticipantes.validarEvento`) e o frontend diz "Data de início obrigatória". Alinhar o backend (e o teste) para "data de início".
- [ ] `PreVisualizacaoLote.jsx`: mostrar os dados do evento (nome, período como sairá no certificado, carga) antes da confirmação do lote.
- [ ] `EmissaoService`: logar o período do evento (início/fim) no começo do lote e do unitário, para diagnóstico no Render.

Vindos do `/revisar` da F8 (2026-11-27): os 5 itens foram resolvidos na branch. Sobrou:
- [ ] `EmissaoService` (lote): `.ra(RegistroAcademico.normalizar(linha.ra()))` ficou redundante desde que `LinhaValidadaDTO.ra` sai normalizado (`91e9ce7`). Inofensivo (`normalizar` é idempotente); simplificar para `linha.ra()` se quiser.
- [ ] Frontend sem testes automatizados: `ehExterno` (`registroAcademico.js`), `validarFormulario` e o payload do unitário só têm verificação manual. Avaliar Vitest numa fatia própria.

Vindos da análise do 403 do Drive (2026-12-10, causa: refresh token sem o escopo `drive`):
- [ ] Traduzir erros do Google numa classe utilitária testável e mostrar a causa na tela: `ACCESS_TOKEN_SCOPE_INSUFFICIENT` → "token sem permissão (gere de novo com drive, spreadsheets e gmail.send)"; `invalid_grant` → "refresh token expirado ou revogado"; 404 na raiz → "pasta raiz não encontrada ou sem acesso". Hoje `GoogleDriveService.obterOuCriarPastaEvento` embrulha tudo em "Falha na comunicação com o Google Drive." e o `EmailService` diz só "Erro fatal…".
- [ ] 403 por escopo no upload (`fazerUploadCertificado`), no Sheets (`registrarEmissao`) e no `listarArquivosNaPasta` não pode virar só log: abortar o lote ou aparecer no relatório (hoje o lote termina em SUCESSO sem planilha, e a anti-duplicação com lista vazia reenviaria e-mails).

Vindos do `/revisar` da branch da F5a (2026-12-10), nenhum bloqueante:
- [ ] `ParticipanteEntity`/`EventoEntity`: `criado_em`/`atualizado_em` usam `OffsetDateTime.now()` em vez do `Clock` injetado; por isso dois testes do `HistoricoEmissaoServiceTest` dependem de `Thread.sleep(20)`.
- [ ] Nome do evento com espaço nas bordas: o banco faz `trim`, o Drive não (`EmissaoService` usa `nomeEvento` cru). "Semana " e "Semana" viram um evento no banco e duas pastas no Drive (anti-duplicação falha). Mexer na pasta é regra crítica: exige spec.
- [ ] Validar no backend os tamanhos do banco (nome do evento e do participante até 255, e-mail até 320), como foi feito com o RA; hoje só a gravação do histórico falha, no log.
