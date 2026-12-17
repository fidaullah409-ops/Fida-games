package com.fida.coindash.sunsetsprint;

import com.android.billingclient.api.AcknowledgePurchaseParams;
import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.ConsumeParams;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.PurchasesUpdatedListener;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryPurchasesParams;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Google Play Billing bridge for Coin Dash: Sunset Sprint.
 *
 * Product ids (create these in Play Console > Monetize > Products):
 *   coins_small, coins_medium, coins_large  -> consumable coin packs
 *   remove_ads                              -> non-consumable
 *
 * Until the products exist in Play Console, getProducts() reports
 * available=false / no prices and the shop shows a graceful
 * "Coming soon" state. Nothing here can crash the game.
 */
@CapacitorPlugin(name = "CoinBilling")
public class CoinBillingPlugin extends Plugin implements PurchasesUpdatedListener {

    private static final String[] PRODUCT_IDS = {
            "coins_small", "coins_medium", "coins_large", "remove_ads"
    };
    private static final String REMOVE_ADS_ID = "remove_ads";

    private BillingClient billingClient;
    private final Map<String, ProductDetails> productDetails = new HashMap<>();
    private PluginCall pendingBuyCall;
    private String pendingProductId;

    private BillingClient client() {
        if (billingClient == null) {
            billingClient = BillingClient.newBuilder(getContext())
                    .setListener(this)
                    .enablePendingPurchases(PendingPurchasesParams.newBuilder()
                            .enableOneTimeProducts().build())
                    .build();
        }
        return billingClient;
    }

    private interface ReadyCallback {
        void onReady(boolean ok);
    }

    private void withConnection(ReadyCallback cb) {
        BillingClient c;
        try {
            c = client();
        } catch (Exception e) {
            cb.onReady(false);
            return;
        }
        if (c.isReady()) {
            cb.onReady(true);
            return;
        }
        try {
        c.startConnection(new BillingClientStateListener() {
            @Override
            public void onBillingSetupFinished(BillingResult result) {
                cb.onReady(result.getResponseCode() == BillingClient.BillingResponseCode.OK);
            }

            @Override
            public void onBillingServiceDisconnected() {
                cb.onReady(false);
            }
        });
        } catch (Exception e) {
            cb.onReady(false);
        }
    }

    @PluginMethod
    public void getProducts(PluginCall call) {
        try {
        withConnection(ok -> {
            if (!ok) {
                JSObject result = new JSObject();
                result.put("available", false);
                result.put("prices", new JSObject());
                result.put("owned", new JSArray());
                call.resolve(result);
                return;
            }
            List<QueryProductDetailsParams.Product> products = new ArrayList<>();
            for (String id : PRODUCT_IDS) {
                products.add(QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(id)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build());
            }
            QueryProductDetailsParams params = QueryProductDetailsParams.newBuilder()
                    .setProductList(products).build();
            try {
            client().queryProductDetailsAsync(params, (result, detailsResult) -> {
                JSObject prices = new JSObject();
                if (result.getResponseCode() == BillingClient.BillingResponseCode.OK && detailsResult != null) {
                    for (ProductDetails pd : detailsResult.getProductDetailsList()) {
                        productDetails.put(pd.getProductId(), pd);
                        if (pd.getOneTimePurchaseOfferDetails() != null) {
                            prices.put(pd.getProductId(),
                                    pd.getOneTimePurchaseOfferDetails().getFormattedPrice());
                        }
                    }
                }
                queryOwned(call, prices);
            });
            } catch (Exception e) {
                resolveUnavailableProducts(call);
            }
        });
        } catch (Exception e) {
            resolveUnavailableProducts(call);
        }
    }

    private void resolveUnavailableProducts(PluginCall call) {
        JSObject result = new JSObject();
        result.put("available", false);
        result.put("prices", new JSObject());
        result.put("owned", new JSArray());
        call.resolve(result);
    }

    private void queryOwned(PluginCall call, JSObject prices) {
        QueryPurchasesParams params = QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP).build();
        try {
        client().queryPurchasesAsync(params, (result, purchases) -> {
            JSArray owned = new JSArray();
            if (result.getResponseCode() == BillingClient.BillingResponseCode.OK && purchases != null) {
                for (Purchase p : purchases) {
                    if (p.getPurchaseState() == Purchase.PurchaseState.PURCHASED) {
                        for (String id : p.getProducts()) {
                            owned.put(id);
                            // Make sure a past remove_ads purchase is acknowledged.
                            if (REMOVE_ADS_ID.equals(id) && !p.isAcknowledged()) {
                                acknowledge(p, null);
                            }
                        }
                    }
                }
            }
            JSObject out = new JSObject();
            out.put("available", prices.length() > 0);
            out.put("prices", prices);
            out.put("owned", owned);
            call.resolve(out);
        });
        } catch (Exception e) {
            resolveUnavailableProducts(call);
        }
    }

    @PluginMethod
    public void buy(PluginCall call) {
        try {
        String productId = call.getString("productId");
        if (productId == null) {
            resolveBuy(call, false, false, "missing productId");
            return;
        }
        withConnection(ok -> {
            if (!ok) {
                resolveBuy(call, false, false, "billing unavailable");
                return;
            }
            ProductDetails pd = productDetails.get(productId);
            if (pd == null) {
                resolveBuy(call, false, false, "product not configured");
                return;
            }
            List<BillingFlowParams.ProductDetailsParams> paramsList = new ArrayList<>();
            paramsList.add(BillingFlowParams.ProductDetailsParams.newBuilder()
                    .setProductDetails(pd).build());
            BillingFlowParams flowParams = BillingFlowParams.newBuilder()
                    .setProductDetailsParamsList(paramsList).build();
            pendingBuyCall = call;
            pendingProductId = productId;
            BillingResult launch = client().launchBillingFlow(getActivity(), flowParams);
            if (launch.getResponseCode() != BillingClient.BillingResponseCode.OK) {
                pendingBuyCall = null;
                pendingProductId = null;
                resolveBuy(call, false, false, "launch failed: " + launch.getResponseCode());
            }
        });
        } catch (Exception e) {
            resolveBuy(call, false, false, "billing error");
        }
    }

    @Override
    public void onPurchasesUpdated(BillingResult result, List<Purchase> purchases) {
        PluginCall call = pendingBuyCall;
        String productId = pendingProductId;
        pendingBuyCall = null;
        pendingProductId = null;
        if (call == null) return;

        int code = result.getResponseCode();
        if (code == BillingClient.BillingResponseCode.USER_CANCELED) {
            JSObject out = new JSObject();
            out.put("success", false);
            out.put("cancelled", true);
            call.resolve(out);
            return;
        }
        if (code == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) {
            resolveBuy(call, true, false, null);
            return;
        }
        if (code != BillingClient.BillingResponseCode.OK || purchases == null) {
            resolveBuy(call, false, false, "billing error: " + code);
            return;
        }
        for (Purchase p : purchases) {
            if (p.getPurchaseState() != Purchase.PurchaseState.PURCHASED) continue;
            if (productId != null && p.getProducts().contains(productId)) {
                if (REMOVE_ADS_ID.equals(productId)) {
                    acknowledge(p, () -> resolveBuy(call, true, false, null));
                } else {
                    consume(p, () -> resolveBuy(call, true, false, null));
                }
                return;
            }
        }
        resolveBuy(call, false, false, "purchase not confirmed");
    }

    private void consume(Purchase p, Runnable done) {
        ConsumeParams params = ConsumeParams.newBuilder()
                .setPurchaseToken(p.getPurchaseToken()).build();
        client().consumeAsync(params, (result, token) -> {
            if (done != null) done.run();
        });
    }

    private void acknowledge(Purchase p, Runnable done) {
        if (p.isAcknowledged()) {
            if (done != null) done.run();
            return;
        }
        AcknowledgePurchaseParams params = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(p.getPurchaseToken()).build();
        client().acknowledgePurchase(params, result -> {
            if (done != null) done.run();
        });
    }

    private void resolveBuy(PluginCall call, boolean success, boolean cancelled, String error) {
        JSObject out = new JSObject();
        out.put("success", success);
        out.put("cancelled", cancelled);
        if (error != null) out.put("error", error);
        call.resolve(out);
    }
}
