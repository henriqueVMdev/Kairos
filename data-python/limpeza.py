"""Limpeza e normalização das linhas da planilha, antes de gravar no banco.

O frontend já valida a planilha e envia só as linhas válidas, e o backend confere de novo o formato
(Bean Validation). Mesmo assim o Python limpa tudo outra vez: ele é quem grava, e não confia em ninguém.
Quem chamar o serviço direto (pela documentação em /docs, por exemplo) passa pelas mesmas regras.

Cada função recebe um valor "sujo" e devolve o valor padronizado. Exemplos:

    texto:      "  Ana   Ribeiro "          -> "Ana Ribeiro"
    nome:       "MARIA DA SILVA"            -> "Maria da Silva"   (preposições ficam minúsculas)
    segmento:   "IND." / "industria"        -> "Indústria"
    nível:      " b "                       -> "B"
    serviços:   "Link dedicado;telefonia IP; Link  dedicado" -> ["Link dedicado", "telefonia IP"]
    valor:      "R$ 1.800,50"               -> 1800.5
    data:       "17/09/2026" ou 46282       -> date(2026, 9, 17)
    faixa:      "360 mil a 4,8 milhões"     -> 2580000.0 (meio do intervalo)

Regras de descarte (limpar_lote):
    linha sem código, consultor ou segmento   -> linha descartada
    nível diferente de A, B ou C              -> linha descartada
    código repetido com outro consultor, segmento, nível ou faixa -> a repetida é descartada
    e-mail fora do formato                    -> só o e-mail é descartado
    telefone sem DDD + 8 ou 9 dígitos         -> só o telefone é descartado
    valor mensal negativo ou ilegível         -> só o valor é descartado
    serviço repetido no mesmo cliente         -> a repetição é descartada
"""

import re
import unicodedata
from datetime import date, datetime, timedelta

# Preposições que ficam minúsculas no meio de nomes próprios ("Maria da Silva").
PREPOSICOES = {"da", "de", "do", "das", "dos", "e"}

# Sinônimos de segmento: chave sem acento e em maiúsculas -> forma padronizada.
# Segmento fora da lista é aceito, só a escrita é padronizada.
SEGMENTOS = {
    "IND": "Indústria", "IND.": "Indústria", "INDUSTRIA": "Indústria",
    "COM": "Comércio", "COM.": "Comércio", "COMERCIO": "Comércio",
    "SERV": "Serviços", "SERV.": "Serviços", "SERVICO": "Serviços", "SERVICOS": "Serviços",
}

NIVEIS = {"A", "B", "C"}
REGEX_EMAIL = re.compile(r"^[^\s@]+@[^\s@]+\.[^\s@]{2,}$")

# Uma data do Excel pode chegar como número: dias contados a partir de 30/12/1899.
INICIO_EXCEL = date(1899, 12, 30)


def sem_acento(texto: str) -> str:
    """'Indústria' -> 'Industria'. NFD separa a letra do acento; depois o acento (categoria Mn) sai."""
    return "".join(c for c in unicodedata.normalize("NFD", texto) if unicodedata.category(c) != "Mn")


def limpar_texto(valor) -> str | None:
    """Tira espaços do começo, do fim e repetidos no meio. Vazio vira None."""
    if valor is None:
        return None
    texto = re.sub(r"\s+", " ", str(valor)).strip()
    return texto or None


def tudo_igual(texto: str) -> bool:
    """Texto todo em maiúsculas ou todo em minúsculas (precisa virar nome próprio)."""
    return texto == texto.upper() or texto == texto.lower()


def titulo_proprio(texto: str) -> str:
    """'ANA RIBEIRO' -> 'Ana Ribeiro' ; 'maria da silva' -> 'Maria da Silva'."""
    palavras = texto.lower().split(" ")
    return " ".join(p if i > 0 and p in PREPOSICOES else p[:1].upper() + p[1:] for i, p in enumerate(palavras))


def padronizar_nome(valor) -> str | None:
    """Nome de pessoa ou empresa: só muda a capitalização quando ela está toda igual."""
    texto = limpar_texto(valor)
    if texto and tudo_igual(texto):
        return titulo_proprio(texto)
    return texto


def padronizar_segmento(valor) -> str | None:
    texto = limpar_texto(valor)
    if not texto:
        return None
    sinonimo = SEGMENTOS.get(sem_acento(texto.upper()))
    if sinonimo:
        return sinonimo
    return titulo_proprio(texto) if tudo_igual(texto) else texto


def padronizar_nivel(valor) -> str | None:
    """' b ' -> 'B'. Qualquer coisa fora de A, B e C -> None (a linha é descartada)."""
    texto = (limpar_texto(valor) or "").upper()
    return texto if texto in NIVEIS else None


def padronizar_email(valor) -> str | None:
    texto = (limpar_texto(valor) or "").lower()
    return texto if REGEX_EMAIL.match(texto) else None


def padronizar_telefone(valor) -> str | None:
    """Mantém como veio (sem espaços sobrando) se tiver DDD + 8 ou 9 dígitos; senão descarta."""
    texto = limpar_texto(valor)
    if not texto:
        return None
    digitos = re.sub(r"\D", "", texto)
    return texto if len(digitos) in (10, 11) else None


def separar_servicos(valor) -> list[str]:
    """'Link dedicado; Telefonia IP' -> ['Link dedicado', 'Telefonia IP'].

    Aceita lista (o backend já manda separado) ou texto com ; , | / ou quebra de linha.
    Repetições (sem diferenciar maiúsculas, acentos e espaços) ficam só uma vez.
    """
    if valor is None:
        return []
    partes = valor if isinstance(valor, list) else re.split(r"[,;|/\n]", str(valor))
    resultado, vistos = [], set()
    for parte in partes:
        nome = limpar_texto(parte)
        if not nome:
            continue
        chave = sem_acento(nome.lower())
        if chave not in vistos:
            vistos.add(chave)
            resultado.append(nome)
    return resultado


def para_numero(valor) -> float | None:
    """Número no formato brasileiro ou já numérico. Texto com letras ou vazio -> None.

    1800 -> 1800.0 ; "1.800" -> 1800.0 ; "1800,50" -> 1800.5 ; "R$ 1.234,56" -> 1234.56
    """
    if valor is None or isinstance(valor, bool):
        return None
    if isinstance(valor, (int, float)):
        return float(valor)
    texto = str(valor).strip().replace("R$", "").replace(" ", "")
    if not texto or not re.fullmatch(r"-?[\d.,]+", texto):
        return None
    if "," in texto:
        texto = texto.replace(".", "").replace(",", ".")   # vírgula é o decimal
    elif re.fullmatch(r"-?\d{1,3}(\.\d{3})+", texto):
        texto = texto.replace(".", "")                     # pontos separam milhar
    try:
        return float(texto)
    except ValueError:
        return None


def normalizar_data(valor) -> date | None:
    """Data em qualquer formato que a planilha costuma trazer -> date.

    "17/09/2026" -> date(2026, 9, 17)   (dia/mês/ano, o jeito brasileiro)
    "2026-09-17" -> date(2026, 9, 17)   (ISO, como a API manda)
    46282        -> date(2026, 9, 17)   (número de série do Excel)
    "ontem"      -> None                (ilegível: o campo é descartado)
    """
    if valor is None or valor == "":
        return None
    if isinstance(valor, datetime):
        return valor.date()
    if isinstance(valor, date):
        return valor
    if isinstance(valor, (int, float)):
        return INICIO_EXCEL + timedelta(days=int(valor))
    texto = str(valor).strip()
    for formato in ("%d/%m/%Y", "%Y-%m-%d", "%d-%m-%Y", "%d/%m/%y"):
        try:
            return datetime.strptime(texto, formato).date()
        except ValueError:
            continue
    return None


# ---------------------------------------------------------------------------
# Faixa de faturamento -> número de referência (para ordenar e comparar clientes).
# ---------------------------------------------------------------------------

_NUMERO_FAIXA = re.compile(
    r"(\d+(?:[.,]\d+)*)\s*(mil|k|milh(?:ão|ões|ao|oes)|mi|mm|m|bilh(?:ão|ões|ao|oes)|bi)?\b", re.IGNORECASE)


def _multiplicador(unidade: str | None) -> float:
    if not unidade:
        return 1
    u = unidade.lower()
    if u in ("mil", "k"):
        return 1_000
    if u.startswith("bi"):
        return 1_000_000_000
    return 1_000_000  # milhão, milhões, mi, mm, m


def faixa_referencia(texto) -> float | None:
    """Texto da faixa -> número de referência em reais. O texto original continua salvo para a tela.

    "Até 360 mil"            -> 180000.0    (meio de 0 a 360 mil)
    "360 mil a 4,8 milhões"  -> 2580000.0   (meio do intervalo)
    "Acima de 30 milhões"    -> 45000000.0  (1,5 x o limite: estimativa sem teto)
    "R$ 150.000"             -> 150000.0    (valor exato)
    "não informado"          -> None
    """
    texto = limpar_texto(texto)
    if not texto:
        return None
    t = texto.lower()
    numeros, unidades = [], []
    for achado in _NUMERO_FAIXA.finditer(t):
        n = para_numero(achado.group(1))
        if n is not None:
            numeros.append(n)
            unidades.append(achado.group(2))
    if not numeros:
        return None
    # "1 a 5 milhões": o primeiro número herda a unidade do segundo.
    if len(numeros) >= 2 and unidades[0] is None and unidades[1] is not None:
        unidades[0] = unidades[1]
    a = numeros[0] * _multiplicador(unidades[0])
    if len(numeros) >= 2:
        return (a + numeros[1] * _multiplicador(unidades[1])) / 2
    if re.search(r"\b(até|ate|menos de|abaixo de|inferior a)\b", t) or "<" in t:
        return a / 2
    if re.search(r"\b(acima de|mais de|maior que|superior a)\b", t) or ">" in t:
        return a * 1.5
    return a


# ---------------------------------------------------------------------------
# Lote da planilha
# ---------------------------------------------------------------------------

def limpar_linha(linha: dict) -> tuple[dict | None, list[str]]:
    """Uma linha da planilha -> (linha limpa ou None se descartada, avisos do que foi descartado)."""
    avisos = []
    codigo = limpar_texto(linha.get("codigo"))
    consultor = padronizar_nome(linha.get("consultor"))
    segmento = padronizar_segmento(linha.get("segmento"))
    if not codigo or not consultor or not segmento:
        return None, ["sem código, consultor ou segmento"]
    nivel = padronizar_nivel(linha.get("nivel"))
    if nivel is None:
        return None, [f'nível "{linha.get("nivel")}" inválido (use A, B ou C)']

    email = padronizar_email(linha.get("email"))
    if linha.get("email") and email is None:
        avisos.append("e-mail fora do formato descartado")
    telefone = padronizar_telefone(linha.get("telefone"))
    if linha.get("telefone") and telefone is None:
        avisos.append("telefone sem DDD + 8 ou 9 dígitos descartado")
    valor_mensal = para_numero(linha.get("valorMensal"))
    if valor_mensal is not None and valor_mensal < 0:
        valor_mensal = None
    if linha.get("valorMensal") not in (None, "") and valor_mensal is None:
        avisos.append("valor mensal negativo ou ilegível descartado")

    # A faixa pode ser um número exato ("150.000") ou um texto de faixa ("360 mil a 4,8 milhões").
    faturamento = para_numero(linha.get("faturamento"))
    faixa = limpar_texto(linha.get("faixaFaturamento"))
    if faturamento is None and faixa and para_numero(faixa) is not None:
        faturamento, faixa = para_numero(faixa), None
    if faturamento is not None and faturamento < 0:
        faturamento = None
        avisos.append("faturamento negativo descartado")

    return {
        "codigo": codigo,
        "consultor": consultor,
        "segmento": segmento,
        "nivel": nivel,
        "faixaFaturamento": faixa,
        "faixaOrdem": faixa_referencia(faixa),
        "faturamento": faturamento,
        "servicos": separar_servicos(linha.get("servicos")),
        "nome": padronizar_nome(linha.get("nome")),
        "email": email,
        "telefone": telefone,
        "valorMensal": valor_mensal,
    }, avisos


def _assinatura(linha: dict) -> tuple:
    """O que precisa ser igual em duas linhas do mesmo código para serem o mesmo cliente."""
    comparar = lambda v: sem_acento(str(v or "").lower())
    return tuple(comparar(linha[c]) for c in ("consultor", "segmento", "nivel", "faixaFaturamento"))


def limpar_lote(linhas: list[dict]) -> tuple[list[dict], list[dict]]:
    """Limpa todas as linhas e junta as do mesmo código.

    Devolve (clientes limpos, descartes). Cada descarte é {"posicao", "codigo", "motivo"},
    onde posicao é a ordem da linha no envio (1 = primeira).
    """
    por_codigo: dict[str, dict] = {}
    descartes = []
    for posicao, original in enumerate(linhas, start=1):
        limpa, avisos = limpar_linha(original)
        codigo = limpar_texto(original.get("codigo"))
        if limpa is None:
            descartes.append({"posicao": posicao, "codigo": codigo, "motivo": avisos[0]})
            continue
        for aviso in avisos:
            descartes.append({"posicao": posicao, "codigo": codigo, "motivo": aviso})
        anterior = por_codigo.get(limpa["codigo"])
        if anterior is None:
            por_codigo[limpa["codigo"]] = limpa
            continue
        if _assinatura(anterior) != _assinatura(limpa):
            descartes.append({"posicao": posicao, "codigo": codigo,
                              "motivo": "código repetido com outro consultor, segmento, nível ou faixa"})
            continue
        # Mesmo cliente em outra linha (uma linha por serviço): junta serviços e soma o valor mensal.
        anterior["servicos"] = separar_servicos(anterior["servicos"] + limpa["servicos"])
        if limpa["valorMensal"] is not None:
            anterior["valorMensal"] = (anterior["valorMensal"] or 0) + limpa["valorMensal"]
        for campo in ("nome", "email", "telefone"):
            anterior[campo] = anterior[campo] or limpa[campo]
    return list(por_codigo.values()), descartes
