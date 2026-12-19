from safesphere_ai.geometry import point_in_polygon


def test_point_in_square_polygon() -> None:
    square = [(0.1, 0.1), (0.9, 0.1), (0.9, 0.9), (0.1, 0.9)]
    assert point_in_polygon((0.5, 0.5), square) is True
    assert point_in_polygon((0.05, 0.5), square) is False
    assert point_in_polygon((0.95, 0.95), square) is False


def test_invalid_polygon_returns_false() -> None:
    assert point_in_polygon((0.5, 0.5), [(0.0, 0.0), (1.0, 1.0)]) is False
