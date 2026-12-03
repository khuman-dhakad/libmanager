package com.librarysaas.domain.enums;

public enum SeatBracket {
    SEATS_1_50(1, 50),
    SEATS_51_100(51, 100),
    SEATS_101_200(101, 200),
    SEATS_201_PLUS(201, Integer.MAX_VALUE);

    private final int minSeats;
    private final int maxSeats;

    SeatBracket(int minSeats, int maxSeats) {
        this.minSeats = minSeats;
        this.maxSeats = maxSeats;
    }

    public int getMinSeats() {
        return minSeats;
    }

    public int getMaxSeats() {
        return maxSeats;
    }

    public static SeatBracket fromSeatCount(int totalActiveSeats) {
        if (totalActiveSeats < 0) {
            throw new IllegalArgumentException("totalActiveSeats cannot be negative: " + totalActiveSeats);
        }
        if (totalActiveSeats <= 50) {
            return SEATS_1_50;
        }
        if (totalActiveSeats <= 100) {
            return SEATS_51_100;
        }
        if (totalActiveSeats <= 200) {
            return SEATS_101_200;
        }
        return SEATS_201_PLUS;
    }
}
