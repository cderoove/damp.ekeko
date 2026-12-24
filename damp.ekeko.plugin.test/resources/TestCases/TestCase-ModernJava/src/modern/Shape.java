package modern;

public interface Shape {
	double area();
}

class Circle implements Shape {
	double r;
	public double area() { return r * r; }
}

record Square(double side) implements Shape {
	Square { if (side < 0) throw new IllegalArgumentException(); }
	public double area() { return side * side; }
}

enum Unit implements Shape {
	ONE, 
	TWO { public double area() { return 2; } };
	public double area() { return 1; }
}
