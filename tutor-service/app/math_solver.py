"""Bounded exact arithmetic for the tutor's private calculation tool."""
import ast
import operator
import re
from fractions import Fraction

OPERATIONS = {ast.Add: operator.add, ast.Sub: operator.sub,
              ast.Mult: operator.mul, ast.Div: operator.truediv}
LIMIT = 10**15


def _evaluate(node: ast.expr, source: str) -> Fraction:
    if isinstance(node, ast.Constant) and type(node.value) in (int, float):
        # Parse the original decimal digits without rounding through binary floats.
        value = Fraction(ast.get_source_segment(source, node))
    elif isinstance(node, ast.UnaryOp) and isinstance(node.op, (ast.UAdd, ast.USub)):
        operand = _evaluate(node.operand, source)
        value = -operand if isinstance(node.op, ast.USub) else operand
    elif isinstance(node, ast.BinOp) and type(node.op) in OPERATIONS:
        value = OPERATIONS[type(node.op)](_evaluate(node.left, source),
                                         _evaluate(node.right, source))
    elif isinstance(node, ast.BinOp) and isinstance(node.op, ast.Pow):
        base = _evaluate(node.left, source)
        exponent = _evaluate(node.right, source)
        if exponent.denominator != 1 or abs(exponent) > 12 or (base == exponent == 0):
            raise ValueError
        value = base ** int(exponent)
    else:
        raise ValueError
    if max(abs(value.numerator), value.denominator) > LIMIT:
        raise ValueError
    return value


def solve_math(expression: str) -> str:
    """Privately check arithmetic with decimals, parentheses, + - * / and **.

    Use integer powers from -12 to 12. Write percentages as fractions of 100.
    Returns an exact integer or fraction. Never quote the result to the student.
    """
    if len(expression) > 200 or not re.fullmatch(r"[0-9.()+*/ \-]+", expression):
        return "Unsupported expression. Give a conceptual hint."
    try:
        source = expression.strip()
        return str(_evaluate(ast.parse(source, mode="eval").body, source))
    except (ValueError, SyntaxError, ArithmeticError):
        return "Invalid or out-of-range arithmetic. Give a conceptual hint."
