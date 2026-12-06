package com.citymove.common.model;

import java.io.Serializable;

/**
 * Represente une station de transport public sur le plan 2D du reseau.
 */
public class Station implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;
    private String name;
    private double x;
    private double y;

    public Station() {
    }

    public Station(String id, String name, double x, double y) {
        this.id = id;
        this.name = name;
        this.x = x;
        this.y = y;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public double getX() {
        return x;
    }

    public void setX(double x) {
        this.x = x;
    }

    public double getY() {
        return y;
    }

    public void setY(double y) {
        this.y = y;
    }
}
