package modern;

class Client {
	Shape viaLambda = () -> 3;
	Shape viaAnonymous = new Shape() { public double area() { return 4; } };

	double call(Shape s) { return s.area(); }

	String describe(Object o) {
		return switch (o) {
			case Circle c -> "circle";
			case Square(double side) when side > 1 -> """
				large square
				""";
			default -> o instanceof Unit u ? "unit" + u.area() : "other";
		};
	}
}
