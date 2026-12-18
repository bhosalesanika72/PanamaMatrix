package com.panamamatrix;

import com.panamamatrix.service.PricingService;

public class Main {
    public static void main(String[] args) {
        System.out.println("PanamaMatrix - Off-Heap Quantitative Pricing Engine");
        System.out.println("Starter project is ready.");

        PricingService pricingService = new PricingService();
        System.out.println(pricingService.getStatus());
    }
}
