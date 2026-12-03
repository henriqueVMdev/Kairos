"""Teste do serviço FastAPI de ponta a ponta, num banco SQLite temporário (não precisa do PostgreSQL).

Rodar:  .venv/bin/python teste_servico.py   (imprime "ok" se tudo passar)
"""

import os
import tempfile

os.environ["KAIROS_PYTHON_CHAVE"] = "chave-de-teste"
os.environ["KAIROS_DADOS_EXEMPLO"] = "true"

import banco  # noqa: E402

arquivo = os.path.join(tempfile.mkdtemp(), "teste.db")
banco.trocar_banco(f"sqlite:///{arquivo}")

from fastapi.testclient import TestClient  # noqa: E402

import api  # noqa: E402
import main  # noqa: E402

CHAVE = {"X-Chave-Servico": "chave-de-teste"}

with TestClient(api.app) as cliente:  # "with" roda a subida do serviço: tabelas e dados de exemplo
    # Aberto: health e documentação. Fechado: tudo o mais sem a chave.
    assert cliente.get("/health").json() == {"status": "ok", "banco": "ok"}
    assert cliente.get("/docs").status_code == 200 and cliente.get("/redoc").status_code == 200
    assert cliente.post("/clientes/lote", json={"clientes": [{}]}).status_code == 401
    assert cliente.get("/analise/estatisticas", headers={"X-Chave-Servico": "errada"}).status_code == 401

    # Dados de exemplo: 10 clientes, 11 necessidades, 27 meses de histórico.
    assert banco.ler("SELECT COUNT(*) AS n FROM clientes")["n"][0] == 10
    assert banco.ler("SELECT COUNT(*) AS n FROM necessidades")["n"][0] == 11
    assert banco.ler("SELECT COUNT(DISTINCT data) AS n FROM fotografias WHERE exemplo = 1")["n"][0] == 27

    # Lote sujo: o Python limpa, junta as linhas do mesmo código e descarta o que não serve.
    r = cliente.post("/clientes/lote", headers=CHAVE, json={"nomeArquivo": "carteira.xlsx", "clientes": [
        {"codigo": " 2001 ", "consultor": "DIEGO  ALVES", "segmento": "com.", "nivel": "a",
         "faixaFaturamento": "360 mil a 4,8 milhões", "servicos": ["Link dedicado"], "valorMensal": "1.800,00"},
        {"codigo": "2001", "consultor": "Diego Alves", "segmento": "Comércio", "nivel": "A",
         "faixaFaturamento": "360 mil a 4,8 milhões", "servicos": ["Telefonia IP"], "valorMensal": 200},
        {"codigo": "2002", "consultor": "Diego Alves", "segmento": "Serviços", "nivel": "Z"},
        {"codigo": "2003", "consultor": "Diego Alves", "segmento": "Serviços", "nivel": "B", "telefone": "123"},
    ]})
    assert r.status_code == 200, r.text
    corpo = r.json()
    assert (corpo["criados"], corpo["atualizados"]) == (2, 0), corpo
    assert {d["codigo"] for d in corpo["descartados"]} == {"2002", "2003"}, corpo["descartados"]
    novo = banco.ler("SELECT * FROM clientes WHERE codigo = '2001'").iloc[0]
    assert (novo["segmento"], novo["nivel"], novo["faixa_ordem"]) == ("Comércio", "A", 2_580_000), novo
    assert banco.ler("SELECT nome FROM consultor WHERE nome = 'Diego Alves'").shape[0] == 1
    receita = banco.ler(f"SELECT valor, origem FROM contrato WHERE cliente_id = {novo['id']}")
    assert receita.to_dict("records") == [{"valor": 2000.0, "origem": "planilha"}], receita
    assert banco.ler("SELECT COUNT(*) AS n FROM telemetria")["n"][0] == 1

    # Cada envio guarda quais clientes vieram nele (o painel "só desta planilha"): os 2 válidos, não os de exemplo.
    from sqlalchemy import text  # noqa: E402
    import carteira  # noqa: E402
    envio1 = int(banco.ler("SELECT id FROM telemetria")["id"][0])
    ligados = banco.ler(f"SELECT c.codigo FROM envio_clientes e JOIN clientes c ON c.id = e.cliente_id "
                        f"WHERE e.telemetria_id = {envio1}")["codigo"]
    assert sorted(ligados) == ["2001", "2003"], list(ligados)
    # Envio de antes do vínculo (sem linhas em envio_clientes) e um só: a subida liga os clientes de planilha a ele.
    with banco.sessao() as s:
        s.execute(text("DELETE FROM envio_clientes"))
    with banco.sessao() as s:
        assert carteira.vincular_envio_antigo(s) == 2   # os 10 de exemplo ficam de fora
    with banco.sessao() as s:
        assert carteira.vincular_envio_antigo(s) == 0   # já tem vínculo: não refaz

    # Reenvio do mesmo código atualiza (não duplica). E-mail de outro cliente: 409 e nada é gravado.
    r = cliente.post("/clientes/lote", headers=CHAVE, json={"clientes": [
        {"codigo": "2001", "consultor": "Diego Alves", "segmento": "Comércio", "nivel": "B"}]})
    assert r.json()["atualizados"] == 1
    r = cliente.post("/clientes/lote", headers=CHAVE, json={"clientes": [
        {"codigo": "2003", "consultor": "Diego Alves", "segmento": "Serviços", "nivel": "B",
         "email": "metalurgica.souza@exemplo.kairos"}]})
    assert r.status_code == 409 and "metalurgica.souza@exemplo.kairos" in r.json()["detail"], r.text

    # Cadastro à mão: um cliente por vez. Sem código, o serviço gera CAD-xxxx; com código repetido, 409.
    diego = int(banco.ler("SELECT id FROM consultor WHERE nome = 'Diego Alves'")["id"][0])
    r = cliente.post("/clientes", headers=CHAVE, json={
        "nome": "  Padaria   do Zé ", "segmento": "com.", "nivel": "b", "email": "Ze@Padaria.com",
        "faixaFaturamento": "Até 360 mil", "consultorId": diego})
    assert r.status_code == 201, r.text
    cadastrado = banco.ler(f"SELECT * FROM clientes WHERE id = {r.json()['id']}").iloc[0]
    assert (cadastrado["nome"], cadastrado["segmento"], cadastrado["nivel"], cadastrado["email"]) == \
        ("Padaria do Zé", "Comércio", "B", "ze@padaria.com"), cadastrado
    assert cadastrado["codigo"].startswith("CAD-") and cadastrado["faixa_ordem"] == 180_000 and cadastrado["consultor_id"] == diego
    com_codigo = {"nome": "Outro", "segmento": "Serviços", "codigo": "9001"}
    assert cliente.post("/clientes", headers=CHAVE, json=com_codigo).status_code == 201
    assert cliente.post("/clientes", headers=CHAVE, json=com_codigo).status_code == 409        # código repetido
    assert cliente.post("/clientes", headers=CHAVE, json={"nome": "Sem e-mail livre", "segmento": "Serviços",
                                                          "email": "ze@padaria.com"}).status_code == 409
    assert cliente.post("/clientes", headers=CHAVE, json={"nome": "X", "segmento": "Serviços", "nivel": "Z"}).status_code == 400
    assert cliente.post("/clientes", headers=CHAVE, json={"nome": " ", "segmento": "Serviços"}).status_code == 400
    assert cliente.post("/clientes", headers=CHAVE, json={"nome": "X", "segmento": "Serviços", "consultorId": 99999}).status_code == 404
    assert cliente.post("/clientes", json={"nome": "X", "segmento": "Serviços"}).status_code == 401
    assert cliente.delete(f"/clientes/{cadastrado['id']}", headers=CHAVE).status_code == 204

    # Contrato à mão substitui a estimativa; contrato automático não pode ser mexido pela tela.
    id_cliente = int(novo["id"])
    r = cliente.post(f"/clientes/{id_cliente}/contratos", headers=CHAVE,
                     json={"valor": 5000, "status": 1, "dataInicio": "01/11/2026"})
    assert r.status_code == 201
    contratos = banco.ler(f"SELECT id, valor, origem, data_inicio FROM contrato WHERE cliente_id = {id_cliente}")
    assert list(contratos["origem"].isna()) == [True] and str(contratos["data_inicio"][0]) == "2026-11-01", contratos
    assert cliente.patch(f"/contratos/{r.json()['id']}/status", headers=CHAVE, json={"status": 9}).status_code == 400
    # Cliente só com serviços e sem valor mensal: a receita é estimada pelos preços (Link dedicado = 1.800).
    cliente.post("/clientes/lote", headers=CHAVE, json={"clientes": [
        {"codigo": "2004", "consultor": "Diego Alves", "segmento": "Serviços", "nivel": "C", "servicos": "Link dedicado"}]})
    estimado = banco.ler("SELECT id, valor FROM contrato WHERE origem = 'estimado'").iloc[0]
    assert estimado["valor"] == 1800.0, estimado
    automatico = int(estimado["id"])
    assert cliente.delete(f"/contratos/{automatico}", headers=CHAVE).status_code == 400

    # Atendimento, retorno e exclusão de cliente (some com contratos e atendimentos).
    r = cliente.post(f"/clientes/{id_cliente}/atendimentos", headers=CHAVE,
                     json={"resumo": "  Pediu proposta  ", "retornoEm": "2026-12-01", "autor": "Ana Ribeiro"})
    assert r.status_code == 201
    assert cliente.patch(f"/atendimentos/{r.json()['id']}/retorno", headers=CHAVE, json={"feito": True}).status_code == 204
    assert cliente.delete(f"/clientes/{id_cliente}", headers=CHAVE).status_code == 204
    assert banco.ler(f"SELECT COUNT(*) AS n FROM atendimentos WHERE cliente_id = {id_cliente}")["n"][0] == 0
    assert cliente.delete(f"/clientes/{id_cliente}", headers=CHAVE).status_code == 404

    # Preço novo muda a receita estimada.
    antes = banco.ler("SELECT SUM(valor) AS v FROM contrato WHERE origem = 'estimado'")["v"][0]
    assert cliente.put("/precos", headers=CHAVE, json=[{"nome": "Link dedicado", "valorMensal": 2800}]).status_code == 204
    depois = banco.ler("SELECT SUM(valor) AS v FROM contrato WHERE origem = 'estimado'")["v"][0]
    assert depois > antes, (antes, depois)

    # Análise: sinais, previsões, estatísticas e Monte Carlo a partir do banco.
    r = cliente.post("/analise/recalcular", headers=CHAVE).json()
    assert r["gravados"] > 0 and r["previsoes"] > 0, r
    estatisticas = cliente.get("/analise/estatisticas", headers=CHAVE).json()
    carteira = next(e for e in estatisticas if e["recorte"] == "carteira" and e["medida"] == "receita_mensal")
    assert carteira["q1"] <= carteira["mediana"] <= carteira["q3"] and carteira["coeficienteVariacao"] > 0, carteira
    mc = cliente.post("/cenarios/monte-carlo", headers=CHAVE, json={"premissas": {"cParaB": 0.2}, "meta": 100000}).json()
    assert len(mc["p50"]) == 6 and mc["simulacoes"] == 2000, mc

    # Consultor repetido: 409. Necessidade inválida: 400.
    assert cliente.post("/consultores", headers=CHAVE, json={"nome": "ana ribeiro"}).status_code == 409
    assert cliente.post("/necessidades", headers=CHAVE, json={"nome": "x"}).status_code == 400

    # Painel vazio: com o exemplo desligado (o padrão), a subida remove só o que é de exemplo. Cliente de planilha fica.
    import config  # noqa: E402
    import exemplos  # noqa: E402
    config.HISTORICO_DEMO = False   # sem histórico de demonstração, a remoção apaga também as fotografias de exemplo
    de_exemplo = banco.ler("SELECT COUNT(*) AS n FROM clientes WHERE email LIKE '%@exemplo.kairos'")["n"][0]
    reais = banco.ler("SELECT COUNT(*) AS n FROM clientes WHERE email IS NULL OR email NOT LIKE '%@exemplo.kairos'")["n"][0]
    assert de_exemplo == 10 and reais >= 2, (de_exemplo, reais)
    assert exemplos.popular(False) == 10
    assert banco.ler("SELECT COUNT(*) AS n FROM clientes WHERE email LIKE '%@exemplo.kairos'")["n"][0] == 0
    assert banco.ler("SELECT COUNT(*) AS n FROM clientes")["n"][0] == reais
    assert banco.ler("SELECT COUNT(*) AS n FROM fotografias WHERE exemplo = 1")["n"][0] == 0
    assert banco.ler("SELECT COUNT(*) AS n FROM contrato c JOIN clientes k ON k.id = c.cliente_id")["n"][0] >= 0
    assert exemplos.popular(False) == 0          # de novo: nada a remover
    assert banco.ler("SELECT COUNT(*) AS n FROM necessidades")["n"][0] == 11   # a referência fica

    # Histórico de demonstração (o padrão): o gráfico de linha precisa de vários meses, e a planilha não traz datas.
    # Com clientes só de planilha (nenhum de exemplo), a carteira ganha 27 meses inventados, marcados como exemplo.
    config.HISTORICO_DEMO = True
    assert exemplos.popular(False) == 0
    meses = banco.ler("SELECT COUNT(DISTINCT data) AS n FROM fotografias WHERE exemplo = 1")["n"][0]
    assert meses == 27, meses
    assert banco.ler("SELECT COUNT(*) AS n FROM fotografias WHERE exemplo = 1 AND recorte = 'cliente'")["n"][0] == 0
    import fotografia  # noqa: E402
    receita = next(s for s in fotografia.series_mensais() if (s["recorte"], s["metrica"]) == ("carteira", "receita_ativa"))
    assert len(receita["pontos"]) >= 27 and receita["pontos"][0]["valor"] < receita["pontos"][-1]["valor"], receita["pontos"][:2]
    previsoes = cliente.post("/analise/recalcular", headers=CHAVE).json()
    assert previsoes["previsoes"] > 0, previsoes        # com histórico, a previsão de receita existe
    assert exemplos.popular(False) == 0                 # remontar não duplica
    assert banco.ler("SELECT COUNT(DISTINCT data) AS n FROM fotografias WHERE exemplo = 1")["n"][0] == 27

print("ok")
