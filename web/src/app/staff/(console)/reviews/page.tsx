import type { Metadata } from "next";
import { ReviewsView } from "@/components/staff/reviews-view";

export const metadata: Metadata = { title: "Review queue" };

export default function ReviewsPage() {
  return <ReviewsView />;
}
