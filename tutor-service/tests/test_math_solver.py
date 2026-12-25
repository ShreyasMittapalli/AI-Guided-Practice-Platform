import pytest
from app.math_solver import solve_math


@pytest.mark.parametrize(("expression", "answer"), [
    ("347 * 86 + 123", "29965"), ("0.1 + 0.2", "3/10"),
    ("1/3 + 1/6", "1/2"), ("(2 + 3) ** 2", "25"),
    ("2**-3", "1/8"), ("-3**2 + (+1)", "-8"), ("25/100 * 80", "20"),
])
def test_exact_arithmetic(expression, answer):
    assert solve_math(expression) == answer


@pytest.mark.parametrize("expression", [
    "", "1+", "1/0", "0**0", "2**13", "9**(9**9)", "4**0.5",
    "10**12 * 10000", "1/10**12 / 10000", "1e999999", "True",
    "abs(-1)", "(1).__class__", "1//2", "9%2", "1" * 201,
])
def test_rejected(expression):
    assert "conceptual hint" in solve_math(expression)
