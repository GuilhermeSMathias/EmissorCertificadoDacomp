---
id: F5a
titulo: Banco de dados e histórico das emissões
status: concluída            # rascunho | aprovada | em andamento | concluída
branch: feature/F5-banco-dados
criada: 2026-11-27
---

# F5a — Banco de dados e histórico das emissões

## 1. Problema
Hoje o único registro do que foi emitido é a planilha do Sheets (texto solto, sem identidade de evento nem de pessoa) e os PDFs no Drive. Não dá para saber, de forma confiável, quantos certificados uma pessoa já recebeu nem montar as próximas fases (cadastro de eventos F5b, emissão pelo banco F5c, check-in F6) sem uma base estruturada. A F5a cria o banco PostgreSQL e passa a gravar nele cada certificado enviado, sem mudar nada na tela.

## 2. Comportamento esperado
1. A diretoria emite como hoje (lote por CSV ou unitário pelo formulário). Nada muda no frontend.
2. Para cada certificado com status **SUCESSO** (certificado enviado), além do Sheets, o backend grava no banco:
   - o **evento** (reconhecido por nome + data de início; cria se não existir);
   - o **participante** (reconhecido pelo e-mail; cria se não existir, atualiza nome/RA/curso se existir);
   - a **participação** (o vínculo evento ↔ participante, com horas, curso, tipo e data/hora da emissão).
3. EXISTENTE e ERRO **não** gravam nada no banco (igual ao Sheets).
4. Se o banco falhar durante a emissão, o erro é logado e a emissão segue (igual ao Sheets): o participante recebe o certificado e o relatório mostra SUCESSO.
5. O backend **não sobe** sem banco: o Flyway cria/atualiza as tabelas na inicialização.

## 3. Critérios de aceitação
- [x] CA1: Dado um banco vazio, quando o backend sobe, então o Flyway aplica `V1__schema_inicial.sql` e cria `evento`, `participante` e `participacao`.
- [x] CA2: Dado um lote com 3 linhas SUCESSO, 1 EXISTENTE e 1 ERRO, quando é processado, então o banco fica com 1 evento, 3 participantes e 3 participações; EXISTENTE e ERRO não aparecem.
- [x] CA3: Dado um evento "Semana Acadêmica" com início 2026-10-05 já gravado, quando outro lote ou um unitário do mesmo nome (comparado após `trim`) e mesma data de início é emitido, então ele reaproveita o evento existente e atualiza `dataFim` e `cargaHoraria` para os da emissão mais recente.
- [x] CA4: Dado o mesmo nome com outra data de início, quando emitido, então um **novo** evento é criado.
- [x] CA5: Dado um participante já gravado com `Ana@UTFPR.edu.br`, quando um certificado é enviado para `ana@utfpr.edu.br`, então o participante é reaproveitado (e-mail comparado sem diferenciar maiúsculas, gravado em minúsculas e sem espaços) e nome, RA e curso são atualizados para os da emissão atual.
- [x] CA6: Dado um participante externo (`EXTERNO`), quando o certificado é enviado, então o participante é gravado com `ra = 'EXTERNO'` e `curso` nulo, e a participação com `curso` nulo.
- [x] CA7: Dado um lote com horas por linha (F2), quando emitido, então cada participação guarda as horas efetivas daquela linha (as da coluna `Horas` ou, sem ela, a carga do formulário).
- [x] CA8: Dado que o par (evento, participante) já tem participação, quando um novo SUCESSO ocorre para o mesmo par (reemissão após apagar o PDF no Drive), então a participação existente é atualizada (horas, curso, `emitidoEm`) e não é duplicada.
- [x] CA9: Dado que o banco lança exceção ao gravar, quando uma linha é enviada, então o erro é logado com o nome do participante, o resultado continua SUCESSO e as linhas seguintes do lote são processadas (Gmail, Drive e Sheets mockados no teste).
- [x] CA10: Dado o CSV e o formulário atuais, quando emitidos, então o relatório, o Sheets e a anti-duplicação no Drive se comportam exatamente como antes (suíte atual verde).
- [x] CA11 (RA até 10 caracteres, acrescentado em 2026-11-27): o tamanho conta depois do `trim`. Dado um lote com uma linha cujo RA tem 11 ou mais caracteres, quando pré-visualizado ou emitido, então a linha é ERRO com a mensagem "RA com mais de 10 caracteres" e não é emitida; dado um unitário com RA assim, então a resposta é 400; dado o formulário unitário, então o `validarFormulario` recusa RA com mais de 10 caracteres com o toast "RA muito longo" (sem `maxLength` no campo: ele cortaria em silêncio um RA colado). RA com 10 caracteres, `a1234567` e `EXTERNO` continuam válidos.

## 4. Fora do escopo
- Cadastro de eventos/participantes pela tela e endpoints CRUD (F5b).
- Emitir a partir do banco e ativar `FonteDadosBancoStrategy` (F5c).
- Importar o histórico antigo do Sheets. Usar o banco na anti-duplicação (continua sendo o Drive).
- Gravar EXISTENTE/ERRO (auditoria de tentativas). Qualquer mudança no Sheets. No frontend, só o limite do RA (CA11) e a menção a ele no guia lateral (`AjudaEmissao.jsx`).
- Status PENDENTE/APROVADA de participação (vem com a F6).

## 5. Contrato
- **Endpoints:** nenhum novo ou alterado.
- **Schema (`V1__schema_inicial.sql`, PostgreSQL):**
  - `evento(id BIGSERIAL PK, nome VARCHAR(255) NOT NULL, data_inicio DATE NOT NULL, data_fim DATE NULL, carga_horaria NUMERIC(7,2) NOT NULL, criado_em TIMESTAMPTZ NOT NULL, UNIQUE(nome, data_inicio))`
  - `participante(id BIGSERIAL PK, nome VARCHAR(255) NOT NULL, email VARCHAR(320) NOT NULL UNIQUE, ra VARCHAR(10) NOT NULL, curso VARCHAR(20) NULL, criado_em TIMESTAMPTZ NOT NULL, atualizado_em TIMESTAMPTZ NOT NULL)`; `curso` = código (`SI`, `CDIA`), nulo para externo.
  - `participacao(id BIGSERIAL PK, evento_id BIGINT NOT NULL FK, participante_id BIGINT NOT NULL FK, tipo VARCHAR(20) NOT NULL, horas NUMERIC(7,2) NOT NULL, curso VARCHAR(20) NULL, emitido_em TIMESTAMPTZ NOT NULL, UNIQUE(evento_id, participante_id))`; `tipo` = `TipoParticipacao` (hoje sempre `OUVINTE`).
- **Configuração:** `spring.datasource.url=${DB_URL}`, `username=${DB_USER}`, `password=${DB_PASSWORD}`, `spring.jpa.hibernate.ddl-auto=validate`, `spring.jpa.open-in-view=false`, pool Hikari pequeno (máx. 5, por causa do Neon free). Em dev, os `DB_*` ficam no `secrets.properties` e apontam para o Docker local; no Render, ficam no painel (Neon exige `?sslmode=require`).
- **Dependências (`pom.xml`):** starter de Data JPA, starter de Flyway do Boot 4 + `flyway-database-postgresql`, driver `postgresql` (runtime), `h2` (test).
- **Dev local:** `docker-compose.yml` na raiz com `postgres:17` (usuário/senha locais de desenvolvimento, sem segredo real).
- **RA (CA11):** limite de 10 caracteres em `ValidadorParticipantes` (lote: ERRO "RA com mais de 10 caracteres", depois de "RA não informado"; unitário: `DadosInvalidosException` → 400 "O RA do participante deve ter no máximo 10 caracteres.") e no frontend (`validarFormulario`, constante `RA_MAX` em `registroAcademico.js`; sem `maxLength`). Mude os dois juntos.
- **Compatibilidade:** contrato HTTP e formato do CSV inalterados; a única regra nova é o limite do RA (CSV com RA de mais de 10 caracteres passa a ter a linha recusada). Sheets inalterado. Deploy exige o banco Neon e as variáveis `DB_*` no Render **antes** de subir o backend novo.

## 6. Impacto no código
| Arquivo | Mudança |
|---|---|
| `backend/pom.xml`, `application*.properties`, `secrets.properties.example` | dependências e `spring.datasource.*` / `DB_*` |
| `docker-compose.yml` (raiz) | Postgres local |
| `resources/db/migration/V1__schema_inicial.sql` | schema |
| `backend/.../entity/` (novo) | `EventoEntity`, `ParticipanteEntity`, `ParticipacaoEntity` (o `model/` continua como modelo de emissão) |
| `backend/.../repository/` (novo) | `EventoRepository`, `ParticipanteRepository`, `ParticipacaoRepository` |
| `backend/.../service/HistoricoEmissaoService.java` (novo) | `registrarEnvio(...)`: upsert de evento, participante e participação numa transação; engole e loga exceção |
| `service/EmissaoService.java` | chama `registrarEnvio` ao lado de `sheetsService.registrarEmissao` (lote e unitário) |
| `service/RegistroAcademico.java`, `service/ValidadorParticipantes.java` | limite de 10 caracteres do RA (CA11) |
| `frontend/src/registroAcademico.js`, `App.jsx`, `components/AjudaEmissao.jsx` | `RA_MAX` = 10, validação e guia lateral (CA11) |
| testes | `@DataJpaTest` com H2 (modo PostgreSQL) + Flyway; `HistoricoEmissaoService` e `EmissaoServiceTest` com mocks |

## 7. Riscos e regras críticas tocadas
- **Efeitos reais:** nenhum fluxo novo de Gmail/Drive/Sheets; a anti-duplicação (nome do arquivo no Drive) e as pastas não mudam.
- **Falha silenciosa nova:** como no Sheets, um SUCESSO pode ficar sem registro no banco. Fica logado como erro; vai para `armadilhas.md`.
- **Startup:** sem banco o backend não sobe, inclusive `contextLoads` (passa a precisar de Postgres além das `GOOGLE_*`). Testes de controller (`@WebMvcTest`) não são afetados.
- **H2 x PostgreSQL:** a migração deve usar SQL comum aos dois (sem tipos exclusivos do Postgres).
- **Neon free:** suspende quando ocioso; a primeira gravação após inatividade pode demorar alguns segundos (cabe no fluxo, que já é lento por causa do Gmail).
- **Segredos:** URL e senha do banco nunca no repositório.

## 8. Perguntas em aberto
Respondidas com o desenvolvedor em 2026-11-27: divisão F5a/F5b/F5c; Neon; Flyway + H2; Sheets continua, sem importar o histórico; banco falha → loga e segue; participante pelo e-mail; só SUCESSO; evento por nome + data de início; banco obrigatório na inicialização; Docker local.
Detalhes propostos nesta spec (confirmados na aprovação, 2026-11-27):
- [x] P1: participante guarda os dados **da emissão mais recente** (nome, RA, curso) e a participação guarda o curso e as horas **daquela emissão**.
- [x] P2: reemissão do mesmo par evento/participante **atualiza** a participação (CA8), em vez de criar outra.
- [x] P3: nome do evento comparado **exatamente** após `trim` (diferencia maiúsculas, como a pasta do Drive).

## 9. Plano de implementação
Cada passo compila e deixa a suíte verde (`-Dtest=!BackendApplicationTests`). Escrito em 2026-11-27.

- [x] P1 ⚠️ — Dependências e configuração: starters Data JPA e Flyway do Boot 4 + `flyway-database-postgresql`, `postgresql` (runtime), `h2` e starter de teste do Data JPA (test); `spring.datasource.*`/`spring.jpa.*`/Hikari (máx. 5) em `application.properties`; `DB_URL`/`DB_USER`/`DB_PASSWORD` em `secrets.properties.example`; `docker-compose.yml` na raiz (`postgres:17`); `src/test/resources/application-test.properties` com H2 `MODE=PostgreSQL` · arquivos: `pom.xml`, `application.properties`, `secrets.properties.example`, `docker-compose.yml`, `application-test.properties` · teste: suíte atual verde (`@WebMvcTest` e testes puros não carregam datasource) · commit: `chore(banco): dependências JPA, Flyway e PostgreSQL` · executa: Claude principal (pede confirmação antes de mexer no `pom.xml`)
- [x] P2 — Schema e entidades: `db/migration/V1__schema_inicial.sql` (SQL comum a H2 e PostgreSQL), `EventoEntity`, `ParticipanteEntity`, `ParticipacaoEntity` em `entity/`, e os três repositórios com as buscas `findByNomeAndDataInicio`, `findByEmail`, `findByEventoAndParticipante` em `repository/` · teste: `RepositoriosTest` (`@DataJpaTest`, Flyway sobre H2, `ddl-auto=validate`): CA1, unicidades `(nome, data_inicio)`, `email`, `(evento_id, participante_id)` · commit: `feat(banco): schema inicial e entidades do histórico` · executa: `dev-backend`
- [x] P2.1 — RA até 10 caracteres no backend (CA11): `RegistroAcademico.TAMANHO_MAXIMO = 10`; `ValidadorParticipantes` no lote (ERRO "RA com mais de 10 caracteres", contado após `trim`) e no unitário (`DadosInvalidosException`); V1 com `ra VARCHAR(10)` e `ParticipanteEntity` com `length = 10` (ainda não há banco em produção, então a V1 pode mudar) · teste: `ValidadorParticipantesTest` (10 ok, 11 erro, espaços nas bordas não contam, `EXTERNO` ok), `CertificadoControllerTest` (400 no unitário), `RepositoriosTest` verde · commit: `feat(validacao): RA com no máximo 10 caracteres` · executa: `dev-backend`
- [x] P2.2 — RA até 10 caracteres no frontend (CA11): `RA_MAX` em `registroAcademico.js`, limite citado no guia lateral (`AjudaEmissao.jsx`), mensagem `{ titulo, detalhe }` em `validarFormulario` (`App.jsx`) · teste: `npm run lint` e `npm run build`; verificação manual · commit: `feat(frontend): RA com no máximo 10 caracteres` · executa: `dev-frontend`
- [x] P3 — `HistoricoEmissaoService.registrarEnvio(nome, email, ra, curso, nomeEvento, dataInicio, dataFim, cargaEvento, horas, tipo)`: upsert de evento (nome com `trim`, exato), participante (e-mail `trim` + minúsculas; atualiza nome/RA/curso) e participação (atualiza horas/curso/`emitidoEm` se o par existir), numa transação via `TransactionTemplate` · teste: `HistoricoEmissaoServiceTest` (`@DataJpaTest` + `@Import`): CA3, CA4, CA5, CA6, CA8, P1 · commit: `feat(historico): grava evento, participante e participação` · executa: `dev-backend`
- [x] P4 — Falha do banco não interrompe: `registrarEnvio` captura qualquer exceção (inclusive de commit), loga erro com o nome do participante e não relança · teste: `HistoricoEmissaoServiceFalhaTest` (Mockito, repositório lançando exceção): não propaga · commit: `feat(historico): falha do banco é logada sem interromper a emissão` · executa: `dev-backend`
- [x] P5 ⚠️ — Lote: `EmissaoService` recebe `HistoricoEmissaoService` e chama `registrarEnvio` logo após `sheetsService.registrarEmissao`, com as horas e o curso da linha, a carga do formulário como carga do evento e `OUVINTE` · teste: `EmissaoServiceTest` (construtor atualizado, mock do histórico): CA2 (SUCESSO grava, EXISTENTE/ERRO não), CA7 (horas da linha), CA9 (histórico lançando não muda o relatório nem as linhas seguintes), CA10 (testes existentes intactos) · commit: `feat(emissao): registra o histórico no banco no lote` · executa: `dev-backend`
- [x] P6 ⚠️ — Unitário: mesma chamada em `processarEmissaoIndividual` (curso resolvido, nulo para externo; `OUVINTE`) · teste: `EmissaoServiceTest`: SUCESSO grava, EXISTENTE não, externo com curso nulo (CA6) · commit: `feat(emissao): registra o histórico no banco no unitário` · executa: `dev-backend`
- [x] P7 — Memória: `armadilhas.md` (nova falha silenciosa do banco, `contextLoads` precisa de Postgres, deploy: Neon e `DB_*` no Render antes do backend, `ddl-auto=validate` + toda mudança de schema via nova migração `V2__...`), `decisoes.md` (D-08: divisão da F5, Neon, Flyway + H2, banco obrigatório) · teste: — · commit: `docs(memoria): armadilhas e decisão da F5a` · executa: Claude principal
- [x] P8 — Verificação manual (desenvolvedor, sem commit): `docker compose up -d`, `DB_*` no `secrets.properties` com **credenciais Google de teste**, backend sobe e o Flyway cria as tabelas; `contextLoads` verde; um unitário e um lote pequeno em localhost gravam no banco (conferir com `psql`/DBeaver).

## 10. Registro de execução
- **P2 (2026-11-27):** ids como `BIGINT GENERATED BY DEFAULT AS IDENTITY` (em vez de `BIGSERIAL`) e `TIMESTAMP WITH TIME ZONE` (em vez de `TIMESTAMPTZ`): mesmo resultado no PostgreSQL e aceitos pelo H2. Numéricos como `BigDecimal(7,2)`; o P3 converte o `Double` com `setScale(2, HALF_UP)`. Enum `tipo` forçado a `VARCHAR` (`@JdbcTypeCode`), senão o H2 usaria ENUM nativo. Depois da revisão: índice `idx_participacao_participante`, chaves naturais (`nome`/`data_inicio`, `email`) sem setter e teste de que o `ddl-auto` é `validate`. 262 testes verdes.
- **P2.1 (2026-11-27):** sem teste novo no `CertificadoControllerTest` (desvio aceito pelo revisor): no `@WebMvcTest` o `EmissaoService` é mock, então o 400 seria do mock. O 400 do unitário fica provado por `CertificadoControllerTest.deveDevolver400QuandoUnitarioTemDadosInvalidos` (exceção → 400) + `EmissaoServiceTest.deveRecusarUnitarioComRaDeMaisDeDezCaracteresAntesDeQualquerEfeito` (mensagem exata, sem efeitos). `RepositoriosTest` prende a coluna `ra` em 10 (o `validate` não compara tamanho de VARCHAR). 282 testes verdes.
- **P2.2 (2026-11-27):** o `maxLength` previsto saiu (decisão do desenvolvedor): o navegador cortava sem aviso um RA colado (" 1234567890" virava " 123456789", válido e errado). Fica só o `validarFormulario`, como na carga horária e na data de fim. Guia lateral cita o limite no lote, na lista de erros da prévia e no unitário.
- **P3 (2026-11-27):** `HistoricoEmissaoService.registrarEnvio` com 10 parâmetros (sem record), `TransactionTemplate` do auto-config (REQUIRED) e `Clock` injetado (`RelogioConfig`). Depois da revisão: o RA é normalizado no próprio serviço (o unitário pode chegar com " externo " ou RA com espaços) e o Javadoc exige chamada **fora de transação**. `atualizado_em` só muda quando algum dado do participante muda; a última emissão fica em `participacao.emitido_em`. Teste de atomicidade fica para o P4. 299 testes verdes.
- **P4 (2026-11-27):** `try/catch (Exception)` em todo o `registrarEnvio`, inclusive o commit do `TransactionTemplate`; `log.error` com nome, evento e causa. Testes: `HistoricoEmissaoServiceFalhaTest` (template real sobre gerenciador de transação mockado: repositório falhando, commit lançando `UnexpectedRollbackException`, nome nulo) e `HistoricoEmissaoServiceAtomicidadeTest` (commit real no H2 com `NOT_SUPPORTED`; `horas = 100000.0` estoura `NUMERIC(7,2)` e as três tabelas ficam vazias). 304 testes verdes.
- **P5 (2026-11-27):** `registrarEnvio` chamado logo após o Sheets, dentro do `try` da linha (fora dele, uma exceção abortaria o lote inteiro). **CA9 no `EmissaoService`:** sem teste com `doThrow` no histórico, porque o contrato do P4 é "nunca lança" (provado em `HistoricoEmissaoServiceFalhaTest` e `HistoricoEmissaoServiceAtomicidadeTest`); se o `registrarEnvio` um dia voltar a lançar, a linha viraria ERRO com o e-mail já enviado. Os testes do lote conferem só SUCESSO gravando, horas/curso/externo, `dataFim` e a ordem Sheets → histórico com `verifyNoMoreInteractions`. 310 testes verdes.
- **P6 (2026-11-27):** `registrarEnvio` no unitário após o Sheets (horas = carga do formulário, curso já resolvido). O CA9 segue a mesma decisão do P5 (contrato "nunca lança", sem `doThrow`). `historicoService` entrou no `semEfeitos()` e nas `verifyNoInteractions`, então os testes de dados inválidos provam que nada é gravado. Cobertura: CA2 e CA9 compostas (mock + testes do serviço); CA1 no PostgreSQL real e o CA11 no frontend ficam para a verificação manual (P8). 315 testes verdes.
- **P7 (2026-11-27):** memória atualizada como planejado (`c7a6937`).
- **P8 (2026-12-10):** verificação manual do desenvolvedor com banco Docker e credenciais Google de teste: backend sobe, Flyway cria as tabelas (CA1 no PostgreSQL real), unitário e lote gravam só os SUCESSO; conferido no pgAdmin. Durante o P8: a 5432 da máquina é de um PostgreSQL do Windows, então o Docker foi para a **5433** (`77c8fad`); o refresh token de teste estava vencido (`invalid_grant`) e o novo saiu sem o escopo `drive` (403 `ACCESS_TOKEN_SCOPE_INSUFFICIENT`), ambos de configuração, sem mudança no código.
- **Correções fora do escopo, feitas na mesma branch a pedido do desenvolvedor (achadas no P8):**
  - `fix(csv)` (`a5372f0`): `DecodificadorCsv` lê o CSV como UTF-8 estrito e cai para Windows-1252 (CSV do Excel no Windows); antes os acentos viravam "�". **Muda o nome do PDF** de quem tem acento num CSV Windows-1252: reemitir um lote antigo reenvia o e-mail (veja `armadilhas.md`).
  - `fix(layout)` (`3d83496`): só CSS; a página rola em vez de cortar o conteúdo, o guia rola por dentro, a prévia/relatório vão a 820px. Contraria o "sem mudança na tela" da seção 2, aceito pelo desenvolvedor.
  - Ajustes do `/revisar` da branch: `connection-timeout` de 5 s no Hikari (banco fora não trava o lote 30 s por linha). **CA9 revisto (decisão do desenvolvedor, substitui a nota do P5/P6):** o `EmissaoService` passou a envolver o `registrarEnvio` num `try/catch` próprio (`registrarHistoricoSemInterromper`), defesa em profundidade além do contrato "nunca lança"; `EmissaoServiceTest` prova com `doThrow` que lote e unitário seguem SUCESSO. `@DataJpaTest(showSql = false)` nas classes do banco. 327 testes verdes.
